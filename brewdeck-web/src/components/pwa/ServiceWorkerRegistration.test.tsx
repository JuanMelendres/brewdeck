import { render } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ServiceWorkerRegistration } from './ServiceWorkerRegistration';

const register = vi.fn().mockResolvedValue({});

describe('ServiceWorkerRegistration', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    register.mockClear();
    Reflect.deleteProperty(window.navigator, 'serviceWorker');
  });

  function withServiceWorkerSupport() {
    Object.defineProperty(window.navigator, 'serviceWorker', { value: { register }, configurable: true });
  }

  it('registers /sw.js in production', () => {
    vi.stubEnv('NODE_ENV', 'production');
    withServiceWorkerSupport();

    render(<ServiceWorkerRegistration />);

    expect(register).toHaveBeenCalledWith('/sw.js');
  });

  it('does not register in development, where it would serve stale assets', () => {
    vi.stubEnv('NODE_ENV', 'development');
    withServiceWorkerSupport();

    render(<ServiceWorkerRegistration />);

    expect(register).not.toHaveBeenCalled();
  });

  it('does nothing on a browser without service workers', () => {
    vi.stubEnv('NODE_ENV', 'production');

    expect(() => render(<ServiceWorkerRegistration />)).not.toThrow();
  });
});
