import {useQuery} from '@tanstack/react-query';
import {getPlatform} from '@/services/platform';
export function EnvironmentBanner(){const query=useQuery({queryKey:['foundation','platform'],queryFn:({signal})=>getPlatform(signal),staleTime:300000});return query.data?.environment==='TEST'?<div className="environment-banner">Test environment · Fictional acceptance fixtures · No real payments or emergency response</div>:null;}
