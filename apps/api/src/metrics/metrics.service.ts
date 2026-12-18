import { Injectable } from '@nestjs/common';
import { Counter, Histogram, Registry, collectDefaultMetrics } from 'prom-client';

/**
 * Process-local Prometheus registry. Scraped through GET /metrics by the
 * in-cluster Prometheus ServiceMonitor. Labels are deliberately bounded:
 * method, matched route pattern and status code only (no raw URLs or user ids).
 */
@Injectable()
export class MetricsService {
  readonly registry = new Registry();
  readonly contentType: string;

  private readonly requests: Counter<'method' | 'route' | 'status'>;
  private readonly duration: Histogram<'method' | 'route' | 'status'>;

  constructor() {
    collectDefaultMetrics({ register: this.registry });

    this.requests = new Counter({
      name: 'osh_http_requests_total',
      help: 'Total HTTP requests handled by the OpenPath API.',
      labelNames: ['method', 'route', 'status'],
      registers: [this.registry],
    });

    this.duration = new Histogram({
      name: 'osh_http_request_duration_seconds',
      help: 'HTTP request duration in seconds for the OpenPath API.',
      labelNames: ['method', 'route', 'status'],
      buckets: [0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10],
      registers: [this.registry],
    });

    this.contentType = this.registry.contentType;
  }

  observe(method: string, route: string, status: number, durationSeconds: number): void {
    const labels = { method, route, status: String(status) };
    this.requests.inc(labels);
    this.duration.observe(labels, durationSeconds);
  }

  scrape(): Promise<string> {
    return this.registry.metrics();
  }
}
