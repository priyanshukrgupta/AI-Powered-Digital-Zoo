import {useEffect,useState} from 'react';
import {useQuery} from '@tanstack/react-query';
import {Download,FileBarChart2} from 'lucide-react';
import {AccountLayout} from '@/modules/auth/account-pages';
import {apiError} from '@/modules/auth/session';
import {QueryState,text,type Page} from '@/modules/shared/resource-page';
import {http} from '@/services/http';
import {Button} from '@/components/ui/button';
import axios from 'axios';
interface ReportType{code:string;title:string;dateBasis:string}
interface Report{title:string;from:string;to:string;timezone:string;dateBasis:string;generatedAt:string;data:Page}
function localDate(date:Date){return new Date(date.getTime()-date.getTimezoneOffset()*60000).toISOString().slice(0,10);}
async function reportExportError(failure:unknown):Promise<string>{
 if(axios.isAxiosError(failure)&&failure.response){
  const body:unknown=failure.response.data;
  if(body instanceof Blob&&body.size<=65536){
   try{const problem:unknown=JSON.parse(await body.text());
    if(problem&&typeof problem==='object'&&'detail' in problem&&typeof problem.detail==='string'&&problem.detail.trim())return problem.detail;
   }catch{/* Keep malformed/non-JSON download errors out of the user-facing message. */}
  }else if(body&&typeof body==='object'&&'detail' in body&&typeof body.detail==='string'&&body.detail.trim())return body.detail;
  return 'The CSV export could not be completed. Please try again.';
 }
 return apiError(failure);
}
export function ReportsPage(){
 const[type,setType]=useState('');const[page,setPage]=useState(0);const[from,setFrom]=useState(localDate(new Date(Date.now()-30*86400000)));const[to,setTo]=useState(localDate(new Date()));const[filter,setFilter]=useState({from,to});const[error,setError]=useState('');const[exporting,setExporting]=useState(false);
 const types=useQuery({queryKey:['report-types'],queryFn:async()=>(await http.get<ReportType[]>('/api/v1/reports/types')).data});useEffect(()=>{if(!type&&types.data?.length)setType(types.data[0].code);},[types.data,type]);
 const query=useQuery({queryKey:['report',type,filter,page],queryFn:async()=>(await http.get<Report>(`/api/v1/reports/${type}`,{params:{...filter,page,size:20}})).data,enabled:!!type});
 const columns=query.data?.data.items[0]?Object.keys(query.data.data.items[0]):[];
 return <AccountLayout><span className="eyebrow">REAL RECORDS, CLEAR DECISIONS</span><h1>Reports</h1><p className="page-description">Reports use the actual database and your current resource permissions. CSV exports are limited to 5,000 records.</p><section className="panel"><form className="report-filters" onSubmit={event=>{event.preventDefault();setError('');setFilter({from,to});setPage(0);}}><label>Report<select value={type} onChange={event=>{setType(event.target.value);setPage(0);}}>{types.data?.map(option=><option key={option.code} value={option.code}>{option.title}</option>)}</select></label><label>From<input type="date" required value={from} onChange={event=>setFrom(event.target.value)}/></label><label>Through<input type="date" required value={to} onChange={event=>setTo(event.target.value)}/></label><Button><FileBarChart2 size={17}/>Run report</Button></form><QueryState pending={types.isPending} error={types.error} empty={types.data?.length===0}/></section>{error&&<p className="error-banner" role="alert">{error}</p>}<section className="panel"><div className="page-heading"><h2>{query.data?.title||'Report results'}</h2><Button variant="outline" disabled={!query.data||exporting||query.data.data.totalElements>5000} onClick={async()=>{setExporting(true);setError('');try{const{data}=await http.get(`/api/v1/reports/${type}/export`,{params:filter,responseType:'blob',headers:{Accept:'text/csv, application/problem+json'}});const url=URL.createObjectURL(data);const link=document.createElement('a');link.href=url;link.download=`report-${type}-${filter.from}-${filter.to}.csv`;link.click();URL.revokeObjectURL(url);}catch(failure){setError(await reportExportError(failure));}finally{setExporting(false);}}}><Download size={16}/>{exporting?'Exporting…':'Export CSV'}</Button></div><QueryState pending={query.isPending&&!!type} error={query.error} empty={query.data?.data.items.length===0}/>{query.data&&<><p className="data-asof">{query.data.from} through {query.data.to} · {query.data.timezone} · {query.data.dateBasis.includes('snapshot')?'Current snapshot; date filters do not apply':`Date basis: ${query.data.dateBasis.split('.').at(-1)?.replaceAll('_',' ')}`}<br/>Generated {new Date(query.data.generatedAt).toLocaleString()}</p>{query.data.data.totalElements>5000&&<p>Refine this date range to enable a complete CSV export.</p>}<div className="table-scroll report-table"><table><thead><tr>{columns.map(column=><th key={column}>{column.replace(/([A-Z])/g,' $1')}</th>)}</tr></thead><tbody>{query.data.data.items.map(row=><tr key={row.id}>{columns.map(column=><td key={column}>{text(row[column])}</td>)}</tr>)}</tbody></table></div><div className="pagination"><span>{query.data.data.totalElements} records · Page {page+1}</span><div><Button variant="outline" disabled={!page} onClick={()=>setPage(page-1)}>Previous</Button><Button variant="outline" disabled={(page+1)*20>=query.data.data.totalElements} onClick={()=>setPage(page+1)}>Next</Button></div></div></>}</section></AccountLayout>;
}
