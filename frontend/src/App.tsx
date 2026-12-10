import { useMemo } from 'react';
import { BrowserRouter, Link, Route, Routes } from 'react-router-dom';
import type { AuthProvider } from './auth';
import { createApi } from './api';
import { ApiContext, useLoad } from './common';
import { I18nProvider, useI18n } from './i18n';
import { ItemsPage } from './items/ItemsPage';
import { ApprovalsPage, MyRequestsPage, NewRequestPage, RequestDetailPage } from './pages';

function Shell({ api }: { api: ReturnType<typeof createApi> }) {
  const { t, toggle } = useI18n();
  const me = useLoad(() => api.me(), [api]);
  const isApprover = me.data?.roles?.includes('approver') ?? false;
  return (
    <>
      <header className="app-header">
        <nav>
          <Link to="/">{t('navMine')}</Link>
          <Link to="/new">{t('navNew')}</Link>
          <Link to="/items">{t('navItems')}</Link>
          {isApprover ? <Link to="/approvals">{t('navApprovals')}</Link> : null}
        </nav>
        <button type="button" data-testid="lang-toggle" onClick={toggle}>
          {t('langToggle')}
        </button>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<MyRequestsPage />} />
          <Route path="/new" element={<NewRequestPage />} />
          <Route path="/items" element={<ItemsPage />} />
          <Route path="/approvals" element={<ApprovalsPage />} />
          <Route path="/requests/:requestId" element={<RequestDetailPage />} />
        </Routes>
      </main>
    </>
  );
}

export function App({ auth }: { auth: AuthProvider }) {
  const api = useMemo(() => createApi(() => auth.getToken()), [auth]);
  return (
    <I18nProvider>
      <ApiContext.Provider value={api}>
        <BrowserRouter>
          <Shell api={api} />
        </BrowserRouter>
      </ApiContext.Provider>
    </I18nProvider>
  );
}
