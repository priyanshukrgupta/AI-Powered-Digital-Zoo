import { useState, type PropsWithChildren } from 'react';
import { QueryClientProvider } from '@tanstack/react-query';
import { MotionConfig } from 'framer-motion';
import { createQueryClient } from './query-client';
import { AuthProvider } from '@/modules/auth/auth-provider';
import { RealtimeNotifications } from '@/modules/notifications/realtime';
import { EmergencyBanner } from '@/modules/notifications/notification-pages';
import { Toasts } from '@/components/shared/toasts';
import { EnvironmentBanner } from '@/components/shared/environment-banner';

export function AppProviders({ children, bootstrapSession = true }: PropsWithChildren<{ bootstrapSession?: boolean }>) {
  const [queryClient] = useState(createQueryClient);
  return (
    <QueryClientProvider client={queryClient}>
      <MotionConfig reducedMotion="user"><AuthProvider bootstrap={bootstrapSession}>{bootstrapSession && <><EnvironmentBanner /><RealtimeNotifications /><EmergencyBanner /><Toasts /></>}{children}</AuthProvider></MotionConfig>
    </QueryClientProvider>
  );
}
