import { z } from 'zod';
import { http } from './http';

const platformSchema = z.object({
  name: z.string().min(1),
  version: z.string().min(1),
  phase: z.string().regex(/^[A-Z0-9_]+$/),
  authenticationImplemented: z.boolean(),
  environment: z.enum(['TEST','LOCAL','PRODUCTION']).optional(),
});
const healthSchema = z.object({ status: z.enum(['UP', 'DOWN', 'OUT_OF_SERVICE', 'UNKNOWN']) });

export type Platform = z.infer<typeof platformSchema>;
export type Health = z.infer<typeof healthSchema>;

export async function getPlatform(signal?: AbortSignal): Promise<Platform> {
  const response = await http.get<unknown>('/api/v1/platform', { signal });
  return platformSchema.parse(response.data);
}

export async function getHealth(component?: 'mysql' | 'mongodb', signal?: AbortSignal): Promise<Health> {
  const path = component ? `/actuator/health/${component}` : '/actuator/health';
  const response = await http.get<unknown>(path, { signal });
  return healthSchema.parse(response.data);
}
