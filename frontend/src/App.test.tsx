import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { TestAuth } from './auth';

function respond(body: unknown) {
  return new Response(JSON.stringify(body), { status: 200 });
}

describe('App', () => {
  beforeEach(() => {
    localStorage.clear();
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) => {
        if (url.endsWith('/me')) {
          return respond({
            employeeId: 'e',
            name: '承認者',
            departmentId: 'd',
            roles: ['approver'],
          });
        }
        return respond({ items: [], page: 1, totalPages: 1 });
      }),
    );
  });
  afterEach(() => vi.unstubAllGlobals());

  it('承認者には「承認待ち」の入口が出て、言語を切り替えられる', async () => {
    render(<App auth={new TestAuth()} />);
    expect(await screen.findByRole('link', { name: '承認待ち' })).toBeInTheDocument();
    await userEvent.click(screen.getByTestId('lang-toggle'));
    expect(await screen.findByRole('link', { name: 'Approvals' })).toBeInTheDocument();
  });
});
