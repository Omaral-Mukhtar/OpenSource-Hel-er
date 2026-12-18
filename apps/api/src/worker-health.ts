import { createServer, type Server } from 'node:http';

/**
 * Minimal HTTP health endpoint for the BullMQ worker so Kubernetes can run
 * startup/readiness/liveness probes against it without exposing the API.
 */
export function startWorkerHealthServer(port = Number(process.env.WORKER_HEALTH_PORT ?? 4001)): Server {
  const server = createServer((request, response) => {
    if (request.method === 'GET' && request.url === '/health') {
      response.writeHead(200, { 'content-type': 'application/json' });
      response.end(
        JSON.stringify({
          status: 'ok',
          service: 'osh-worker',
          uptimeSeconds: Math.round(process.uptime()),
          timestamp: new Date().toISOString(),
        }),
      );
      return;
    }
    response.writeHead(404, { 'content-type': 'application/json' });
    response.end(JSON.stringify({ statusCode: 404, message: 'Not Found' }));
  });
  server.listen(port, '0.0.0.0');
  return server;
}
