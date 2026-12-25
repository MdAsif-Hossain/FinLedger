import { afterEach, expect, test, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { Readiness as App } from './App';
afterEach(() => { cleanup(); vi.unstubAllGlobals(); });
test('renders real readiness and recovers after an unavailable response', async () => {
  const fetcher = vi.fn().mockResolvedValueOnce({ok: false, json: async () => ({status:'DOWN'})})
    .mockResolvedValueOnce({ok: true, json: async () => ({status:'UP'})});
  vi.stubGlobal('fetch', fetcher);
  render(<App/>);
  expect(await screen.findByText(/Unavailable/)).toBeVisible();
  fireEvent.click(screen.getByRole('button', {name:'Check again'}));
  expect(await screen.findByText('Ready · database connected')).toBeVisible();
  expect(screen.getByText('Sandbox · simulated EUR')).toBeVisible();
});
test('does not claim readiness from a malformed response', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ok:true, json:async () => ({healthy:true})}));
  render(<App/>);
  expect(await screen.findByText(/Unavailable/)).toBeVisible();
});
