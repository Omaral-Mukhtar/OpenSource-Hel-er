#!/usr/bin/env bash
# One-time provisioning for the OpenPath EC2 host (Ubuntu 24.04 LTS).
# Creates/reuses a key pair, security group, instance and Elastic IP, and prints
# the values needed for the GitHub "production" environment.
#
# Requirements: AWS CLI v2 with valid credentials (aws sts get-caller-identity).
# Usage:
#   AWS_REGION=us-east-1 INSTANCE_TYPE=t3.large deploy/ec2/provision.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
REGION="${AWS_REGION:-${AWS_DEFAULT_REGION:-us-east-1}}"
INSTANCE_TYPE="${INSTANCE_TYPE:-t3.large}"
INSTANCE_NAME="${INSTANCE_NAME:-openpath-ec2}"
KEY_NAME="${KEY_NAME:-openpath-deploy}"
KEY_DIR="${KEY_DIR:-$HOME/.openpath/ec2}"
KEY_FILE="$KEY_DIR/${KEY_NAME}.pem"
SG_NAME="${SG_NAME:-openpath-ec2}"
VOLUME_SIZE="${VOLUME_SIZE:-30}"
# Port 22 must be reachable by GitHub-hosted runners, whose IPs change.
# Key-only SSH, no password auth, fail2ban and IMDSv2 are enabled by default.
SSH_CIDR="${SSH_CIDR:-0.0.0.0/0}"
WEB_CIDR="${WEB_CIDR:-0.0.0.0/0}"

export AWS_REGION="$REGION"
export AWS_DEFAULT_REGION="$REGION"

aws sts get-caller-identity >/dev/null
ACCOUNT_ID="$(aws sts get-caller-identity --query Account --output text)"
echo "Using AWS account ${ACCOUNT_ID} in ${REGION}"

mkdir -p "$KEY_DIR"
chmod 700 "$KEY_DIR"

# --- Key pair ---------------------------------------------------------------
if [[ ! -f "$KEY_FILE" ]]; then
  if aws ec2 describe-key-pairs --key-names "$KEY_NAME" >/dev/null 2>&1; then
    echo "Key pair ${KEY_NAME} exists in AWS but ${KEY_FILE} is missing." >&2
    echo "Restore the private key there or delete the AWS key pair and re-run." >&2
    exit 1
  fi
  echo "==> creating key pair ${KEY_NAME}"
  aws ec2 create-key-pair --key-name "$KEY_NAME" --key-type rsa \
    --query KeyMaterial --output text > "$KEY_FILE"
  chmod 600 "$KEY_FILE"
else
  echo "==> reusing key pair ${KEY_NAME} (${KEY_FILE})"
fi

# --- Default VPC + security group ------------------------------------------
VPC_ID="$(aws ec2 describe-vpcs --filters Name=isDefault,Values=true --query 'Vpcs[0].VpcId' --output text)"
if [[ -z "$VPC_ID" || "$VPC_ID" == "None" ]]; then
  echo "No default VPC found in ${REGION}; create one or adapt deploy/ec2/provision.sh." >&2
  exit 1
fi

SG_ID="$(aws ec2 describe-security-groups \
  --filters "Name=group-name,Values=${SG_NAME}" "Name=vpc-id,Values=${VPC_ID}" \
  --query 'SecurityGroups[0].GroupId' --output text 2>/dev/null || true)"
if [[ -z "$SG_ID" || "$SG_ID" == "None" ]]; then
  echo "==> creating security group ${SG_NAME}"
  SG_ID="$(aws ec2 create-security-group \
    --group-name "$SG_NAME" \
    --description "OpenPath web (3000) and SSH for deployment" \
    --vpc-id "$VPC_ID" --query GroupId --output text)"
fi

authorize() {
  local port="$1" cidr="$2" description="$3"
  aws ec2 authorize-security-group-ingress --group-id "$SG_ID" \
    --ip-permissions "IpProtocol=tcp,FromPort=${port},ToPort=${port},IpRanges=[{CidrIp=${cidr},Description=${description}}]" \
    >/dev/null 2>&1 || true
}
authorize 22 "$SSH_CIDR" "SSH (GitHub Actions deployment)"
authorize 3000 "$WEB_CIDR" "OpenPath web"
echo "==> security group ${SG_ID} allows tcp/22 from ${SSH_CIDR} and tcp/3000 from ${WEB_CIDR}"

# --- AMI --------------------------------------------------------------------
AMI_ID="$(aws ssm get-parameter \
  --name /aws/service/canonical/ubuntu/server/24.04/stable/current/amd64/hvm/ebs-gp3/ami-id \
  --query Parameter.Value --output text)"
if [[ -z "$AMI_ID" || "$AMI_ID" == "None" ]]; then
  echo "Could not resolve the Ubuntu 24.04 AMI id." >&2
  exit 1
fi

# --- Instance ---------------------------------------------------------------
INSTANCE_ID="$(aws ec2 describe-instances \
  --filters "Name=tag:Name,Values=${INSTANCE_NAME}" "Name=instance-state-name,Values=pending,running,stopped" \
  --query 'Reservations[].Instances[0].InstanceId' --output text | awk '{print $1}')"

if [[ -z "$INSTANCE_ID" || "$INSTANCE_ID" == "None" ]]; then
  echo "==> launching ${INSTANCE_TYPE} instance ${INSTANCE_NAME} (AMI ${AMI_ID})"
  INSTANCE_ID="$(aws ec2 run-instances \
    --image-id "$AMI_ID" \
    --instance-type "$INSTANCE_TYPE" \
    --key-name "$KEY_NAME" \
    --security-group-ids "$SG_ID" \
    --count 1 \
    --metadata-options 'HttpTokens=required,HttpEndpoint=enabled' \
    --block-device-mappings "[{\"DeviceName\":\"/dev/sda1\",\"Ebs\":{\"VolumeSize\":${VOLUME_SIZE},\"VolumeType\":\"gp3\",\"DeleteOnTermination\":true}}]" \
    --tag-specifications "ResourceType=instance,Tags=[{Key=Name,Value=${INSTANCE_NAME}},{Key=Project,Value=openpath}]" \
    --user-data "file://${ROOT}/deploy/ec2/user-data.sh" \
    --query 'Instances[0].InstanceId' --output text)"
else
  echo "==> reusing instance ${INSTANCE_ID}"
  STATE="$(aws ec2 describe-instances --instance-ids "$INSTANCE_ID" --query 'Reservations[0].Instances[0].State.Name' --output text)"
  if [[ "$STATE" == "stopped" ]]; then
    echo "==> starting stopped instance ${INSTANCE_ID}"
    aws ec2 start-instances --instance-ids "$INSTANCE_ID" >/dev/null
  fi
fi

aws ec2 wait instance-running --instance-ids "$INSTANCE_ID"
aws ec2 wait instance-status-ok --instance-ids "$INSTANCE_ID"

# --- Elastic IP -------------------------------------------------------------
ALLOCATION_ID="$(aws ec2 describe-addresses \
  --filters "Name=instance-id,Values=${INSTANCE_ID}" \
  --query 'Addresses[0].AllocationId' --output text 2>/dev/null || true)"
if [[ -z "$ALLOCATION_ID" || "$ALLOCATION_ID" == "None" ]]; then
  echo "==> allocating and associating an Elastic IP"
  ALLOCATION_ID="$(aws ec2 allocate-address --domain vpc \
    --tag-specifications "ResourceType=elastic-ip,Tags=[{Key=Name,Value=${INSTANCE_NAME}},{Key=Project,Value=openpath}]" \
    --query AllocationId --output text)"
  aws ec2 associate-address --instance-id "$INSTANCE_ID" --allocation-id "$ALLOCATION_ID" >/dev/null
fi
PUBLIC_IP="$(aws ec2 describe-addresses --allocation-ids "$ALLOCATION_ID" --query 'Addresses[0].PublicIp' --output text)"

# --- Wait for cloud-init (Docker + Compose installed, /opt/openpath ready) ---
echo "==> waiting for cloud-init bootstrap on ${PUBLIC_IP}"
for attempt in $(seq 1 60); do
  if ssh -i "$KEY_FILE" -o IdentitiesOnly=yes -o StrictHostKeyChecking=accept-new -o ConnectTimeout=5 \
      "ubuntu@${PUBLIC_IP}" 'cloud-init status 2>/dev/null | grep -q "status: done" && docker compose version >/dev/null 2>&1 && test -w /opt/openpath' \
      >/dev/null 2>&1; then
    echo "    cloud-init bootstrap complete"
    break
  fi
  if [[ "$attempt" == "60" ]]; then
    echo "Warning: cloud-init did not report ready after 5 minutes; check /var/log/openpath-bootstrap.log on the host." >&2
  fi
  sleep 5
done

cat > "$KEY_DIR/provision-output.env" <<EOF
AWS_REGION=${REGION}
INSTANCE_ID=${INSTANCE_ID}
INSTANCE_TYPE=${INSTANCE_TYPE}
SECURITY_GROUP_ID=${SG_ID}
ELASTIC_IP=${PUBLIC_IP}
KEY_FILE=${KEY_FILE}
APP_URL=http://${PUBLIC_IP}:3000
EOF
chmod 600 "$KEY_DIR/provision-output.env"

cat <<EOF

Provisioned successfully (details saved to ${KEY_DIR}/provision-output.env):
  Instance:       ${INSTANCE_ID} (${INSTANCE_TYPE})
  Elastic IP:     ${PUBLIC_IP}
  App URL:        http://${PUBLIC_IP}:3000
  SSH key file:   ${KEY_FILE}

Cloud-init installs Docker and Compose in the background; allow ~60-90s after
first launch before the first deployment. Next steps:

  1. Build /opt/openpath/.env from deploy/ec2/env.production.example with
     NEXT_PUBLIC_APP_URL=http://${PUBLIC_IP}:3000 (and Supabase redirect URLs).
  2. Create GitHub environment "production" with a required reviewer and add:
       EC2_HOST=${PUBLIC_IP}
       EC2_USER=ubuntu
       EC2_SSH_KEY=<contents of ${KEY_FILE}>
       EC2_ENV_FILE=<contents of the production .env file>
       GHCR_USER / GHCR_TOKEN  (if GHCR packages are private)
  3. Run the deploy-ec2 workflow (or merge to main so the docker workflow triggers it).
EOF
