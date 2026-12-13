import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from '@/modules/auth/auth-provider';
import { setSession } from '@/modules/auth/session';
import { http } from '@/services/http';
import { TicketBookingPage } from './booking-pages';
beforeEach(() => setSession(null));afterEach(() => vi.restoreAllMocks());
function app(){return render(<QueryClientProvider client={new QueryClient({defaultOptions:{queries:{retry:false}}})}><AuthProvider bootstrap={false}><MemoryRouter><TicketBookingPage /></MemoryRouter></AuthProvider></QueryClientProvider>);}
it('states pay-at-gate and requires visitor authentication before reservation',async()=>{vi.spyOn(http,'get').mockResolvedValue({data:{items:[],totalElements:0}});app();expect(screen.getByText('Pay at gate · Pending')).toBeInTheDocument();expect(screen.getByRole('link',{name:'Sign in as a visitor to book'})).toHaveAttribute('href','/login');expect(screen.queryByRole('button',{name:'Confirm pay-at-gate booking'})).not.toBeInTheDocument();});
it('does not fabricate ticket prices or availability when the API fails',async()=>{vi.spyOn(http,'get').mockRejectedValue(new Error('Unavailable'));app();expect(await screen.findByRole('alert')).toBeInTheDocument();expect(screen.queryByText('places currently available')).not.toBeInTheDocument();});
