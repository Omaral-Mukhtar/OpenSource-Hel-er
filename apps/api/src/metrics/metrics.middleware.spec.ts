import { EventEmitter } from 'node:events';
import type { NextFunction, Request, Response } from 'express';
import { MetricsMiddleware } from './metrics.middleware';
import { MetricsService } from './metrics.service';

function responseDouble(): Response & EventEmitter {
  const response = new EventEmitter() as Response & EventEmitter;
  response.statusCode = 200;
  return response;
}

describe('MetricsMiddleware', () => {
  it('records the matched route pattern, method and final status', async () => {
    const metrics = new MetricsService();
    const middleware = new MetricsMiddleware(metrics);
    const request = { method: 'GET', baseUrl: '', route: { path: '/health' } } as Request;
    const response = responseDouble();
    const next = jest.fn() as NextFunction;

    middleware.use(request, response, next);
    response.statusCode = 503;
    response.emit('finish');

    expect(next).toHaveBeenCalledTimes(1);
    const text = await metrics.scrape();
    expect(text).toContain(
      'osh_http_requests_total{method="GET",route="/health",status="503"} 1',
    );
    expect(text).toContain('osh_http_request_duration_seconds_count');
  });

  it('does not use raw URLs as a label for unmatched requests', async () => {
    const metrics = new MetricsService();
    const middleware = new MetricsMiddleware(metrics);
    const request = { method: 'GET', baseUrl: '', originalUrl: '/secret/123' } as Request;
    const response = responseDouble();

    middleware.use(request, response, jest.fn() as NextFunction);
    response.statusCode = 404;
    response.emit('finish');

    const text = await metrics.scrape();
    expect(text).toContain('route="unmatched"');
    expect(text).not.toContain('/secret/123');
  });
});
