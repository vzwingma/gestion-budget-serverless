import { defineConfig } from '@playwright/test';

/**
 * Tests d'API sur la QUA réelle (AP 009), bloquants pour la mise en PROD.
 * Lancement : `npm run e2e` (variables : voir README.md).
 */
export default defineConfig({
    testDir: './specs',
    outputDir: './test-results',
    globalSetup: './support/global-setup.ts',
    // Séquentiel : les scénarios écrivent sur le même compte de test en QUA
    fullyParallel: false,
    workers: 1,
    forbidOnly: !!process.env.CI,
    // Une relance en CI pour absorber un démarrage à froid des Lambdas, jamais plus
    retries: process.env.CI ? 1 : 0,
    timeout: 60_000,
    reporter: process.env.CI
        ? [['github'], ['list'], ['html', { outputFolder: './playwright-report', open: 'never' }]]
        : [['list'], ['html', { outputFolder: './playwright-report', open: 'never' }]],
});
