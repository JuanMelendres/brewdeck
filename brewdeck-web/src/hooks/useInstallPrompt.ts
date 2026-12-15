'use client';

import { useCallback, useEffect, useState, useSyncExternalStore } from 'react';

/** Chromium's install event; not in the DOM typings yet. */
export interface BeforeInstallPromptEvent extends Event {
  prompt: () => Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

export interface InstallPrompt {
  /** The browser offered installation (Chrome, Edge, Android); `install()` opens its dialog. */
  canInstall: boolean;
  /** iPhone/iPad Safari: no install event, the user adds the app from the Share menu. */
  isIos: boolean;
  /** Already running as the installed app. */
  isStandalone: boolean;
  install: () => Promise<void>;
}

function detectIos(): boolean {
  const { userAgent, platform, maxTouchPoints } = window.navigator;
  // iPadOS reports itself as a Mac, so a touch screen tells them apart.
  return /iPad|iPhone|iPod/.test(userAgent) || (platform === 'MacIntel' && maxTouchPoints > 1);
}

function detectStandalone(): boolean {
  const iosStandalone = (window.navigator as Navigator & { standalone?: boolean }).standalone === true;
  return iosStandalone || window.matchMedia?.('(display-mode: standalone)').matches === true;
}

const noSubscription = () => () => {};
const serverSnapshot = () => false;

function subscribeToDisplayMode(onChange: () => void) {
  const query = window.matchMedia?.('(display-mode: standalone)');
  query?.addEventListener?.('change', onChange);
  return () => query?.removeEventListener?.('change', onChange);
}

/**
 * Whether and how the web app can be installed on this device (PWA). Device checks read `false` on
 * the server and during hydration, so the server HTML and the first client render match.
 */
export function useInstallPrompt(): InstallPrompt {
  const [deferred, setDeferred] = useState<BeforeInstallPromptEvent | null>(null);
  const [installed, setInstalled] = useState(false);
  const isIos = useSyncExternalStore(noSubscription, detectIos, serverSnapshot);
  const runsStandalone = useSyncExternalStore(subscribeToDisplayMode, detectStandalone, serverSnapshot);

  useEffect(() => {
    const onPrompt = (event: Event) => {
      // Keep the browser's own mini-infobar away; the app shows its own button instead.
      event.preventDefault();
      setDeferred(event as BeforeInstallPromptEvent);
    };
    const onInstalled = () => {
      setDeferred(null);
      setInstalled(true);
    };
    window.addEventListener('beforeinstallprompt', onPrompt);
    window.addEventListener('appinstalled', onInstalled);
    return () => {
      window.removeEventListener('beforeinstallprompt', onPrompt);
      window.removeEventListener('appinstalled', onInstalled);
    };
  }, []);

  const install = useCallback(async () => {
    if (!deferred) return;
    await deferred.prompt();
    await deferred.userChoice;
    // An install event can be used only once.
    setDeferred(null);
  }, [deferred]);

  return { canInstall: deferred !== null, isIos, isStandalone: runsStandalone || installed, install };
}
