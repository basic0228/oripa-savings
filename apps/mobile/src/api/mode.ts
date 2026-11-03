export const serverMode = import.meta.env?.VITE_DATA_MODE === 'SERVER'
// Presentation and mock mutation calls share the same boundary. LIVE remains disabled.
export const simulationControlsEnabled = (import.meta.env?.VITE_FINANCE_PROVIDER ?? 'MOCK') === 'MOCK' && import.meta.env?.VITE_ALLOW_LIVE_TRANSFERS !== 'true'
