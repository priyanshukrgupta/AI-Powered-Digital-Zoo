export interface Invitation {
  status: 'PENDING' | 'SENT' | 'ACTIVATED' | 'EXPIRED' | 'FAILED' | null;
  channel: 'SMTP' | 'LOCAL_FILE' | 'UNRECORDED';
  delivery: 'QUEUED' | 'SMTP_ACCEPTED' | 'FILE_READY' | 'FAILED' | 'UNRECORDED';
  expiresAt: string;
  deliveredAt: string | null;
  errorCode: string | null;
}
const labels = { PENDING: 'Pending', SENT: 'Sent', ACTIVATED: 'Activated', EXPIRED: 'Expired', FAILED: 'Failed' };
const failures: Record<string, string> = {
  SMTP_NOT_CONFIGURED: 'SMTP settings are incomplete.',
  SMTP_AUTHENTICATION_FAILED: 'SMTP authentication failed. Check the App Password and restart the backend.',
  SMTP_CONNECTION_OR_SEND_FAILED: 'The SMTP connection or sending attempt failed.',
  SMTP_DELIVERY_PAUSED: 'SMTP delivery is paused by the current mail mode.',
  LEGACY_DELIVERY_UNTRACKED: 'Reissue this earlier invitation to use the current delivery channel.',
  DELIVERY_FAILED: 'The delivery attempt failed. Check the mail configuration.',
};
export function InvitationStatus({ invitation }: { invitation: Invitation | null | undefined }) {
  if (!invitation) return <span>—</span>;
  const accepted = invitation.channel === 'SMTP' && invitation.delivery === 'SMTP_ACCEPTED' && !!invitation.deliveredAt;
  const status = invitation.status === 'SENT' && !accepted ? 'PENDING' : invitation.status;
  return <div><span className="badge">{status ? labels[status] : 'Earlier invitation'}</span>
    <small>{invitation.channel === 'LOCAL_FILE'
      ? invitation.delivery === 'FILE_READY' ? 'Local file ready · Not emailed' : 'Private local file delivery'
      : invitation.channel === 'SMTP' ? accepted ? 'SMTP accepted · Inbox delivery is not guaranteed' : 'SMTP email delivery' : 'Earlier delivery was not tracked'}</small>
    {status !== 'ACTIVATED' && <small>Link expires: {new Date(invitation.expiresAt).toLocaleString()}</small>}
    {status === 'FAILED' && <small>{failures[invitation.errorCode || ''] || 'This activation link is no longer usable. Reissue the invitation.'}</small>}
  </div>;
}
