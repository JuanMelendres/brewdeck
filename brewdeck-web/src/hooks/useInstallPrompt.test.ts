import { act, renderHook } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useInstallPrompt } from './useInstallPrompt';

function installEvent(outcome: 'accepted' | 'dismissed' = 'accepted') {
  const event = new Event('beforeinstallprompt', { cancelable: true });
  const prompt = vi.fn().mockResolvedValue(undefined);
  Object.assign(event, { prompt, userChoice: Promise.resolve({ outcome }) });
  return { event, prompt };
}

function setUserAgent(userAgent: string, platform = 'Linux x86_64', maxTouchPoints = 0) {
  vi.spyOn(window.navigator, 'userAgent', 'get').mockReturnValue(userAgent);
  vi.spyOn(window.navigator, 'platform', 'get').mockReturnValue(platform);
  // jsdom has no maxTouchPoints.
  Object.defineProperty(window.navigator, 'maxTouchPoints', { value: maxTouchPoints, configurable: true });
}

describe('useInstallPrompt', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
    Reflect.deleteProperty(window.navigator, 'maxTouchPoints');
  });

  it('cannot install until the browser offers it', () => {
    const { result } = renderHook(() => useInstallPrompt());

    expect(result.current).toMatchObject({ canInstall: false, isIos: false, isStandalone: false });
  });

  it('keeps the browser prompt and opens it on install, only once', async () => {
    const { result } = renderHook(() => useInstallPrompt());
    const { event, prompt } = installEvent();

    act(() => {
      window.dispatchEvent(event);
    });
    expect(event.defaultPrevented).toBe(true);
    expect(result.current.canInstall).toBe(true);

    await act(() => result.current.install());

    expect(prompt).toHaveBeenCalledTimes(1);
    expect(result.current.canInstall).toBe(false);
  });

  it('counts as installed after the appinstalled event', () => {
    const { result } = renderHook(() => useInstallPrompt());

    act(() => {
      window.dispatchEvent(installEvent().event);
      window.dispatchEvent(new Event('appinstalled'));
    });

    expect(result.current).toMatchObject({ canInstall: false, isStandalone: true });
  });

  it('recognizes an iPhone and an iPad that reports itself as a Mac', () => {
    setUserAgent('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)');
    expect(renderHook(() => useInstallPrompt()).result.current.isIos).toBe(true);

    vi.restoreAllMocks();
    setUserAgent('Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)', 'MacIntel', 5);
    expect(renderHook(() => useInstallPrompt()).result.current.isIos).toBe(true);
  });

  it('knows when it already runs as the installed app', () => {
    // jsdom has no matchMedia.
    vi.stubGlobal('matchMedia', () => ({ matches: true }) as MediaQueryList);

    const { result } = renderHook(() => useInstallPrompt());

    expect(result.current.isStandalone).toBe(true);
  });
});
