import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { applyInitialTheme } from './theme';
import App from './App';
import './styles.css';

applyInitialTheme();

createRoot(document.getElementById('root') as HTMLElement).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
