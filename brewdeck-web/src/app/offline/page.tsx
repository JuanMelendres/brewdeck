import { AuthLayout } from '@/components/auth/AuthLayout';
import { OfflineView } from '@/components/pwa/OfflineView';

/** Cached by the service worker at install time and served for any page the network cannot load. */
export default function OfflinePage() {
  return (
    <AuthLayout>
      <OfflineView />
    </AuthLayout>
  );
}
