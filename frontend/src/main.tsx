import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { createAuth } from './auth';
import './styles.css';

const root = document.getElementById('root');
if (!root) throw new Error('root 要素がありません');

createAuth().then((auth) => {
  createRoot(root).render(
    <StrictMode>
      <App auth={auth} />
    </StrictMode>,
  );
});
