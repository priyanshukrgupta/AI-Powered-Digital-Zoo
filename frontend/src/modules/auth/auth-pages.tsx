import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Leaf, ShieldCheck } from 'lucide-react';
import { SiteShell } from '@/components/shared/site-shell';
import { Button } from '@/components/ui/button';
import { apiError, authTransport, csrf, dashboardPath, registerVisitor, signIn } from './session';

export function AuthPage({ mode }: { mode: 'login' | 'register' }) {
  const navigate = useNavigate(); const [error, setError] = useState('');
  const schema = z.object({ email: z.email('Enter a valid email address'), password: z.string().min(mode === 'register' ? 12 : 1, mode === 'register' ? 'Use at least 12 characters' : 'Enter your password').max(72), displayName: mode === 'register' ? z.string().trim().min(2, 'Enter your name').max(120) : z.string().optional() });
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm({ resolver: zodResolver(schema) });
  return <SiteShell><main id="main-content" className="auth-layout content-width"><section className="auth-intro"><span className="eyebrow"><Leaf size={16} />AI-POWERED DIGITAL ZOO</span><h1>A little closer<br /><em>to the wild.</em></h1><p>Plan a visit, stay informed, and connect with the people caring for our wildlife.</p><span className="auth-trust"><ShieldCheck size={18} />Secure access for visitors and zoo teams</span></section>
    <section className="auth-card"><span className="eyebrow">{mode === 'register' ? 'WELCOME TO THE ZOO' : 'WELCOME BACK'}</span><h2>{mode === 'register' ? 'Create your visitor account' : 'Sign in to your account'}</h2><p>{mode === 'register' ? 'Your next visit begins here.' : 'Enter your details to continue.'}</p>
      <form onSubmit={handleSubmit(async values => { setError(''); try { const session = mode === 'register' ? await registerVisitor({ ...values, displayName: values.displayName! }) : await signIn(values); navigate(dashboardPath(session.user), { replace: true }); } catch (e) { setError(apiError(e)); } })} noValidate>
        {mode === 'register' && <label>Full name<input autoComplete="name" {...register('displayName')} aria-invalid={!!errors.displayName} /><small className="field-error">{errors.displayName?.message}</small></label>}
        <label>Email address<input type="email" autoComplete="email" {...register('email')} aria-invalid={!!errors.email} /><small className="field-error">{errors.email?.message}</small></label>
        <label>Password<input type="password" autoComplete={mode === 'register' ? 'new-password' : 'current-password'} {...register('password')} aria-invalid={!!errors.password} /><small className="field-error">{errors.password?.message}</small></label>
        {mode === 'login' && <Link className="form-link" to="/forgot-password">Forgot password?</Link>}
        {error && <p role="alert" className="error-banner">{error}</p>}<Button type="submit" disabled={isSubmitting}>{isSubmitting ? 'Please wait…' : mode === 'register' ? 'Create account' : 'Sign in'}</Button>
      </form><p className="auth-switch">{mode === 'register' ? 'Already have an account? ' : 'New to the zoo? '}<Link to={mode === 'register' ? '/login' : '/register'}>{mode === 'register' ? 'Sign in' : 'Create a visitor account'}</Link></p>
    </section></main></SiteShell>;
}
export function ForgotPasswordPage() {
  const [message, setMessage] = useState(''); const [error, setError] = useState('');
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm({ resolver: zodResolver(z.object({ email: z.email('Enter a valid email address') })) });
  return <SiteShell><main id="main-content" className="auth-card standalone"><span className="eyebrow">ACCOUNT RECOVERY</span><h1>Forgot your password?</h1><p>Request a one-time link to choose a new password.</p>
    <form onSubmit={handleSubmit(async body => { setError(''); try { await csrf(); const result = await authTransport.post<{ message: string }>('/api/v1/auth/forgot-password', body); setMessage(result.data.message); } catch (e) { setError(apiError(e)); } })} noValidate>
      <label>Email address<input type="email" autoComplete="email" {...register('email')} /><small className="field-error">{errors.email?.message}</small></label>
      {message && <p role="status" className="success-banner">{message}</p>}{error && <p role="alert" className="error-banner">{error}</p>}<Button type="submit" disabled={isSubmitting}>{isSubmitting ? 'Requesting…' : 'Request reset link'}</Button>
    </form><Link to="/login">Return to sign in</Link></main></SiteShell>;
}
export function ResetPasswordPage({ activation = false }: { activation?: boolean }) {
  const [params] = useSearchParams(); const token = params.get('token'); const [done, setDone] = useState(false); const [error, setError] = useState('');
  const schema = z.object({ password: z.string().min(12, 'Use at least 12 characters').max(72), confirmation: z.string() }).refine(value => value.password === value.confirmation, { path: ['confirmation'], message: 'Passwords must match' });
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm({ resolver: zodResolver(schema) });
  return <SiteShell><main id="main-content" className="auth-card standalone"><span className="eyebrow">{activation ? 'ACCOUNT ACTIVATION' : 'ACCOUNT RECOVERY'}</span><h1>{activation ? 'Welcome to the team' : 'Choose a new password'}</h1>
    {!token ? <p role="alert" className="error-banner">This link is missing its verification token. Request a new link.</p> : done ? <div className="success-banner" role="status"><p>{activation ? 'Your account is active.' : 'Your password has been changed.'} Sign in with your new password.</p><Link to="/login">Sign in</Link></div> : <form onSubmit={handleSubmit(async values => { setError(''); try { await csrf(); await authTransport.post(`/api/v1/auth/${activation ? 'activate-staff' : 'reset-password'}`, { token, password: values.password }); setDone(true); } catch (e) { setError(apiError(e)); } })} noValidate>
      <label>New password<input type="password" autoComplete="new-password" {...register('password')} /><small className="field-error">{errors.password?.message}</small></label><label>Confirm password<input type="password" autoComplete="new-password" {...register('confirmation')} /><small className="field-error">{errors.confirmation?.message}</small></label>
      {error && <p role="alert" className="error-banner">{error}</p>}<Button type="submit" disabled={isSubmitting}>{isSubmitting ? 'Saving…' : activation ? 'Activate account' : 'Reset password'}</Button></form>}
  </main></SiteShell>;
}
