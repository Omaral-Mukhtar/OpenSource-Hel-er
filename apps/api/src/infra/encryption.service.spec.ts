jest.mock('../config/env', () => ({
  getEnv: () => ({
    GITHUB_TOKEN_ENC_KEY: 'AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=',
  }),
}));

import { EncryptionService } from './encryption.service';

describe('EncryptionService', () => {
  const service = new EncryptionService();

  it('TC-02 round-trips a GitHub token without storing plaintext', () => {
    const token = 'gho_test_token_value';
    const encrypted = service.encrypt(token);
    expect(encrypted).toMatch(/^v1\./);
    expect(encrypted).not.toContain(token);
    expect(service.decrypt(encrypted)).toBe(token);
  });

  it('TC-02 rejects a tampered payload instead of returning garbage', () => {
    const encrypted = service.encrypt('gho_test_token_value');
    const parts = encrypted.split('.');
    parts[3] = `${parts[3]?.slice(0, -2)}xx`;
    expect(() => service.decrypt(parts.join('.'))).toThrow();
  });
});
