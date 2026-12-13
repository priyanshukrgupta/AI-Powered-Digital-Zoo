import {render,screen,waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {afterEach,beforeEach,expect,it,vi} from 'vitest';
import {AppProviders} from '@/app/providers';
import {setSession,type User} from '@/modules/auth/session';
import {http} from '@/services/http';
import {SosPage} from './sos-pages';
const visitor:User={id:'safety-visitor',email:'safety@example.test',displayName:'Safety Fixture',phone:null,preferredLanguage:'en',status:'ACTIVE',roles:['VISITOR'],permissions:['booking.create'],directPermissions:[],version:0};
function app(user=visitor){setSession({user,accessToken:'fixture-token',expiresAt:Date.now()+600000});return render(<AppProviders bootstrapSession={false}><MemoryRouter><SosPage/></MemoryRouter></AppProviders>);}
beforeEach(()=>{setSession(null);vi.spyOn(http,'get').mockImplementation(async path=>({data:String(path).includes('/map/locations')?[{id:'landmark-one',name:'Main gate'}]:{items:[],totalElements:0}}));});afterEach(()=>{vi.restoreAllMocks();setSession(null);});
it('submits a known-landmark visitor request without accepting workflow status',async()=>{const post=vi.spyOn(http,'post').mockResolvedValue({data:{id:'sos-one',reference:'SOS-FIXTURE'}});app();await screen.findByRole('option',{name:'Main gate'});await userEvent.selectOptions(screen.getByLabelText(/Assistance category/),'OTHER');await userEvent.selectOptions(screen.getByLabelText(/Known zoo landmark/),'landmark-one');await userEvent.type(screen.getByLabelText(/Describe the assistance needed/),'Need help finding our group.');await userEvent.click(screen.getByRole('button',{name:'Submit SOS request'}));await waitFor(()=>expect(post).toHaveBeenCalledWith('/api/v1/sos',{category:'OTHER',locationId:'landmark-one',locationDetails:'',description:'Need help finding our group.'},{headers:{'Idempotency-Key':expect.any(String)}}));expect(await screen.findByRole('status')).toHaveTextContent('SOS-FIXTURE');});
it('does not show visitor submission controls to a responder-only staff account',async()=>{app({...visitor,roles:['STAFF'],permissions:['sos.respond']});expect(screen.queryByRole('button',{name:'Submit SOS request'})).not.toBeInTheDocument();expect(await screen.findByText('No records yet')).toBeInTheDocument();});
