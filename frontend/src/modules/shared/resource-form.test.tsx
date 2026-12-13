import { render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { RecordForm } from './resource-page';

it('keeps the required marker inside the label text while preserving native validation', () => {
  render(<RecordForm fields={[{ name: 'name', label: 'Animal name', required: true }]} onSubmit={vi.fn()} />);
  const input = screen.getByRole('textbox', { name: 'Animal name' });
  const label = input.closest('label');
  expect(input).toBeRequired();
  expect(label?.firstElementChild?.tagName).toBe('SPAN');
  expect(label?.firstElementChild).toHaveTextContent('Animal name *');
  expect(label?.firstElementChild?.querySelector('[aria-hidden="true"]')).toHaveTextContent('*');
});
