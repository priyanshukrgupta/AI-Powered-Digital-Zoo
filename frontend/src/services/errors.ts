import axios from 'axios';

export function connectionError(error: unknown): string {
  if (axios.isAxiosError(error) && error.response?.status === 503) {
    return 'The service is temporarily unavailable.';
  }
  if (axios.isAxiosError(error) && error.code === 'ECONNABORTED') {
    return 'The service took too long to respond.';
  }
  return 'The service could not be reached or returned an unexpected response.';
}
