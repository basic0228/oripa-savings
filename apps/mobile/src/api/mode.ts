export const serverMode = import.meta.env?.VITE_DATA_MODE === 'SERVER'
// Explicit test builds only. The customer build does not initiate simulated or live transfers.
const qaMode = import.meta.env?.VITE_INTERNAL_QA === 'true'
export const simulationControlsEnabled = qaMode && (import.meta.env?.VITE_FINANCE_PROVIDER ?? 'MOCK') === 'MOCK' && import.meta.env?.VITE_ALLOW_LIVE_TRANSFERS !== 'true'
