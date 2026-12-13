import {expect,it} from 'vitest';
import {findRoute,type Landmark} from './map-routing';
const nodes:Landmark[]=['a','b','c'].map((id,index)=>({id,name:id,kind:'OTHER',x:index,y:0,accessible:true}));
it('uses measured configured paths and an accessible alternative',()=>{const paths=[{id:'ab',fromLocationId:'a',toLocationId:'b',lengthMeters:20,accessible:false},{id:'ac',fromLocationId:'a',toLocationId:'c',lengthMeters:30,accessible:true},{id:'cb',fromLocationId:'c',toLocationId:'b',lengthMeters:40,accessible:true}];expect(findRoute(nodes,paths,'a','b')).toEqual({nodes:['a','b'],meters:20});expect(findRoute(nodes,paths,'a','b',true)).toEqual({nodes:['a','c','b'],meters:70});});
it('does not invent navigation when walkway data is absent',()=>{expect(findRoute(nodes,[],'a','b')).toBeNull();expect(findRoute(nodes,[],'missing','b')).toBeNull();});
