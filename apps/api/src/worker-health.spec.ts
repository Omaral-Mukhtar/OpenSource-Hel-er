import type { AddressInfo } from 'node:net';
import { startWorkerHealthServer } from './worker-health';

describe('worker health server', () => {
  it('returns ok on /health and 404 elsewhere', async () => {
    const server = startWorkerHealthServer(0);
    await new Promise<void>((resolve) => server.once('listening', () => resolve()));
    const { port } = server.address() as AddressInfo;

    try {
      const ok = await fetch(`http://127.0.0.1:${port}/health`);
      expect(ok.status).toBe(200);
      expect(await ok.json()).toMatchObject({ status: 'ok', service: 'osh-worker' });

      const missing = await fetch(`http://127.0.0.1:${port}/nope`);
      expect(missing.status).toBe(404);
    } finally {
      await new Promise<void>((resolve, reject) =>
        server.close((error) => (error ? reject(error) : resolve())),
      );
    }
  });
});
