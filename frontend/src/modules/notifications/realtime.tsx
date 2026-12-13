import { useEffect, useSyncExternalStore } from 'react';
import { Client } from '@stomp/stompjs';
import { useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/modules/auth/auth-provider';
import { sessionSnapshot, refreshSession } from '@/modules/auth/session';
let status = 'Offline';const listeners = new Set<() => void>();
function update(value: string){status=value;listeners.forEach(listener=>listener());}
export function useRealtimeStatus(){return useSyncExternalStore(listener=>{listeners.add(listener);return()=>listeners.delete(listener);},()=>status);}
export function RealtimeNotifications(){
 const { session } = useAuth();const cache=useQueryClient();
 useEffect(()=>{
  if(!session){update('Sign in for live updates');return;}
  const apiOrigin=import.meta.env.VITE_API_BASE_URL||window.location.origin;const url=new URL('/ws',apiOrigin);url.protocol=url.protocol==='https:'?'wss:':'ws:';
  let live=true;const client=new Client({brokerURL:url.toString(),reconnectDelay:5000,connectionTimeout:8000,heartbeatIncoming:10000,heartbeatOutgoing:10000,debug:()=>{}});
  client.beforeConnect=async()=>{let current=sessionSnapshot();if(current&&current.expiresAt<=Date.now()+30000)current=await refreshSession();if(!current){void client.deactivate();return;}client.connectHeaders={Authorization:`Bearer ${current.accessToken}`};update('Connecting');};
  client.onConnect=()=>{if(!live)return;update('Live');void cache.invalidateQueries({queryKey:['notifications']});client.subscribe('/user/queue/notifications',message=>{try{const data=JSON.parse(message.body);if(typeof data.notificationId!=='string')return;void cache.invalidateQueries({queryKey:['notifications']});void cache.invalidateQueries({queryKey:['announcements']});void cache.invalidateQueries({queryKey:['dashboard']});void cache.invalidateQueries({queryKey:['sos']});}catch{update('Update received; refresh to recover');}});};
  client.onWebSocketClose=()=>{if(live)update('Reconnecting; history remains available');};client.onStompError=()=>{if(live)update('Connection unavailable; using saved history');};client.onWebSocketError=()=>{if(live)update('Connection unavailable; using saved history');};client.activate();
  return()=>{live=false;void client.deactivate();};
 },[session?.accessToken,cache]);return null;
}
