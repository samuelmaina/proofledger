import { afterEach, describe, expect, it } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import App from './App';

afterEach(() => {
  localStorage.clear();
  delete document.documentElement.dataset.theme;
  delete document.documentElement.dataset.accent;
});

describe('Themes', () => {
  it('switches between light and dark and remembers the choice', async () => {
    render(<App />);
    expect(await screen.findByRole('button', { name: 'Switch to dark theme' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Switch to dark theme' }));

    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(localStorage.getItem('proofledger.theme')).toBe('dark');
    expect(screen.getByRole('button', { name: 'Switch to light theme' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Switch to light theme' }));
    expect(document.documentElement.dataset.theme).toBe('light');
    expect(localStorage.getItem('proofledger.theme')).toBe('light');
  });

  it('switches between three accent themes and remembers the choice', async () => {
    render(<App />);
    expect(await screen.findByRole('button', { name: 'Use emerald accent' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Use emerald accent' }));
    expect(document.documentElement.dataset.accent).toBe('emerald');
    expect(localStorage.getItem('proofledger.accent')).toBe('emerald');

    fireEvent.click(screen.getByRole('button', { name: 'Use amber accent' }));
    expect(document.documentElement.dataset.accent).toBe('amber');
    expect(localStorage.getItem('proofledger.accent')).toBe('amber');

    fireEvent.click(screen.getByRole('button', { name: 'Use indigo accent' }));
    expect(document.documentElement.dataset.accent).toBe('indigo');
    expect(localStorage.getItem('proofledger.accent')).toBe('indigo');
  });

  it('restores a saved theme and accent on load', async () => {
    localStorage.setItem('proofledger.theme', 'dark');
    localStorage.setItem('proofledger.accent', 'emerald');
    render(<App />);
    expect(await screen.findByRole('button', { name: 'Switch to light theme' })).toBeInTheDocument();
    expect(document.documentElement.dataset.theme).toBe('dark');
    expect(document.documentElement.dataset.accent).toBe('emerald');
  });
});
