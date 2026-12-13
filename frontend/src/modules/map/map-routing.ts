export interface Landmark {id:string;name:string;kind:string;x:number;y:number;description?:string;accessible:boolean}
export interface MapPath {id:string;fromLocationId:string;toLocationId:string;lengthMeters:number;accessible:boolean}
export function findRoute(nodes:Landmark[],paths:MapPath[],from:string,to:string,accessibleOnly=false):{nodes:string[];meters:number}|null{
 const eligible=new Set(nodes.filter(node=>!accessibleOnly||node.accessible).map(node=>node.id));if(!eligible.has(from)||!eligible.has(to))return null;
 const distance=new Map<string,number>([[from,0]]),previous=new Map<string,string>(),pending=new Set(eligible);
 while(pending.size){let current:string|undefined;for(const node of pending)if(current===undefined||(distance.get(node)??Infinity)<(distance.get(current)??Infinity))current=node;if(current===undefined||!Number.isFinite(distance.get(current)))break;pending.delete(current);if(current===to)break;
  for(const path of paths){if(accessibleOnly&&!path.accessible)continue;const next=path.fromLocationId===current?path.toLocationId:path.toLocationId===current?path.fromLocationId:null;if(!next||!pending.has(next))continue;const candidate=distance.get(current)!+Number(path.lengthMeters);if(candidate<(distance.get(next)??Infinity)){distance.set(next,candidate);previous.set(next,current);}}
 }
 if(!distance.has(to))return null;const result=[to];while(result[0]!==from){const parent=previous.get(result[0]);if(!parent)return null;result.unshift(parent);}return{nodes:result,meters:distance.get(to)!};
}
