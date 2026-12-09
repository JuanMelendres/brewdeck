import { act, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { TurnstileWidget } from './TurnstileWidget';
import { renderWithTheme } from '@/test/renderWithTheme';
import { installTurnstileStub } from '@/test/turnstileStub';

describe('TurnstileWidget', () => {
  afterEach(() => {
    delete window.turnstile;
    document.head.querySelectorAll('script[src*="challenges.cloudflare.com"]').forEach((s) => s.remove());
  });

  it('renders the challenge with the site key and locale, and reports the token', async () => {
    // Arrange
    const stub = installTurnstileStub();
    const onToken = vi.fn();

    // Act
    renderWithTheme(<TurnstileWidget siteKey="site-key" onToken={onToken} resetSignal={0} />, {
      locale: 'es',
    });
    await waitFor(() => expect(stub.api.render).toHaveBeenCalled());
    act(() => stub.solve('token-1'));

    // Assert
    expect(stub.api.render).toHaveBeenCalledWith(
      expect.any(HTMLElement),
      expect.objectContaining({ sitekey: 'site-key', language: 'es' }),
    );
    expect(onToken).toHaveBeenLastCalledWith('token-1');
  });

  it('clears the token when it expires', async () => {
    // Arrange
    const stub = installTurnstileStub();
    const onToken = vi.fn();
    renderWithTheme(<TurnstileWidget siteKey="site-key" onToken={onToken} resetSignal={0} />);
    await waitFor(() => expect(stub.api.render).toHaveBeenCalled());

    // Act
    act(() => stub.expire());

    // Assert
    expect(onToken).toHaveBeenLastCalledWith(null);
  });

  it('resets the widget when the reset signal changes, and removes it on unmount', async () => {
    // Arrange
    const stub = installTurnstileStub();
    const { rerender, unmount } = renderWithTheme(
      <TurnstileWidget siteKey="site-key" onToken={vi.fn()} resetSignal={0} />,
    );
    await waitFor(() => expect(stub.api.render).toHaveBeenCalled());

    // Act
    rerender(<TurnstileWidget siteKey="site-key" onToken={vi.fn()} resetSignal={1} />);
    unmount();

    // Assert
    expect(stub.api.reset).toHaveBeenCalledWith('widget-1');
    expect(stub.api.remove).toHaveBeenCalledWith('widget-1');
  });

  it('explains the problem when Cloudflare’s script cannot load', async () => {
    // Arrange: no window.turnstile, so the widget appends the script tag.
    renderWithTheme(<TurnstileWidget siteKey="site-key" onToken={vi.fn()} resetSignal={0} />);
    const script = await waitFor(() => {
      const tag = document.head.querySelector<HTMLScriptElement>(
        'script[src*="challenges.cloudflare.com"]',
      );
      expect(tag).not.toBeNull();
      return tag as HTMLScriptElement;
    });

    // Act
    act(() => {
      script.dispatchEvent(new Event('error'));
    });

    // Assert
    expect(await screen.findByText(/security check could not load/i)).toBeInTheDocument();
  });
});
