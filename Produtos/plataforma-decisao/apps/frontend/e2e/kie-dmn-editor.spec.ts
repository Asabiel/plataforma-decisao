import { expect, test } from '@playwright/test';
import { installEnginesApiMock } from './support/mock-engines-api';

test.describe('Editor Visual DMN Sob Demanda e Rascunho Seguro (US-010)', () => {
  test('CT-01..CT-08: deve abrir editor lazy-loaded, iniciar modelo base, salvar rascunho, bloquear XXE/inválido preservando XML e importar/exportar .dmn', async ({
    page,
  }) => {
    const suffix = Date.now();
    const dmnKey = `credito-dmn-${suffix}`;
    const dmnNamespace = `https://plataforma-decisao.local/dmn/${dmnKey}`;

    await installEnginesApiMock(
      page,
      [],
      [],
      [
        {
          id: 'kie-e2e-1',
          engineKey: dmnKey,
          engineType: 'APACHE_KIE_DMN',
          name: 'Motor Crédito E2E DMN',
          description: 'Motor DMN para validação E2E do editor visual e rascunho',
          modelNamespace: dmnNamespace,
          modelName: 'CreditoE2E',
          latestPublishedVersion: null,
          version: 0,
          createdAt: '2026-11-21T20:00:00Z',
          updatedAt: '2026-11-21T20:00:00Z',
        },
      ]
    );

    // 1. Acessa detalhe do motor DMN sem rascunho ainda e abre o Editor DMN
    await page.goto(`/kie-engines/${dmnKey}`);
    await expect(page.getByRole('heading', { name: 'Motor Crédito E2E DMN' })).toBeVisible();
    await expect(page.getByText('Nenhum rascunho DMN salvo ainda')).toBeVisible();

    await page.getByRole('link', { name: 'Editor DMN (Rascunho)' }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}/editor$`));
    await expect(page.getByRole('heading', { name: 'Editor DMN — Motor Crédito E2E DMN' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Nenhum rascunho DMN salvo' })).toBeVisible();

    // 2. Inicia modelo DMN 1.5 padrão com 1 clique e aguarda carregamento sob demanda e boot do iframe
    await page.getByRole('button', { name: 'Iniciar modelo DMN base' }).click();
    await expect(page.locator('[aria-label="Editor visual DMN Apache KIE"]')).toBeVisible();
    await expect(page.locator('.visual-host__loading')).toHaveCount(0, { timeout: 20_000 });
    await expect(page.frameLocator('#dmn-editor-standalone').getByText('Classificacao')).toBeVisible({
      timeout: 25_000,
    });

    // Alterna para Código XML (.dmn) para inspecionar modelo gerado e voltar ao Visual
    await page.getByRole('tab', { name: 'Código XML (.dmn)' }).click();
    const xmlTextarea = page.locator('#dmn-xml-editor');
    await expect(xmlTextarea).toBeVisible();
    await expect(xmlTextarea).toHaveValue(/CreditoE2E/);
    await expect(xmlTextarea).toHaveValue(/Classificacao/);

    await page.getByRole('tab', { name: 'Editor Visual DMN' }).click();
    await expect(page.locator('[aria-label="Editor visual DMN Apache KIE"]')).toBeVisible();

    // 3. Salva rascunho v0 e valida resumo persistido no retorno aos detalhes
    await page.getByRole('button', { name: 'Salvar rascunho' }).click();
    await expect(page.getByRole('status')).toContainText('Rascunho DMN salvo com sucesso na versão 0.');
    await expect(page.getByLabel('Resumo do rascunho DMN')).toContainText('Classificacao');

    await page.getByRole('link', { name: /Voltar para detalhes do motor DMN/i }).click();
    await expect(page).toHaveURL(new RegExp(`/kie-engines/${dmnKey}$`));
    await expect(page.locator('.draft-summary-card')).toContainText('v0');
    await expect(page.locator('.draft-summary-card')).toContainText('Classificacao');
    await expect(page.getByRole('link', { name: 'Abrir no Editor DMN' })).toBeVisible();

    // 4. Retorna ao editor e testa bloqueio XXE (400) + XML inválido (422) preservando conteúdo
    await page.getByRole('link', { name: 'Abrir no Editor DMN' }).click();
    await expect(page.locator('.visual-host__loading')).toHaveCount(0, { timeout: 20_000 });
    await expect(page.frameLocator('#dmn-editor-standalone').getByText('Classificacao')).toBeVisible({
      timeout: 25_000,
    });
    await page.getByRole('tab', { name: 'Código XML (.dmn)' }).click();

    const xxePayload =
      '<?xml version="1.0" encoding="UTF-8"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]><definitions name="X"/>';
    await xmlTextarea.fill(xxePayload);
    await page.getByRole('button', { name: 'Salvar rascunho' }).click();
    await expect(page.getByRole('alert')).toContainText('DMN_SECURITY_VIOLATION');
    await expect(xmlTextarea).toHaveValue(xxePayload);

    const invalidDmnPayload = '<definitions xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/" name="SemDecisao"/>';
    await xmlTextarea.fill(invalidDmnPayload);
    await page.getByRole('button', { name: 'Salvar rascunho' }).click();
    await expect(page.getByRole('alert')).toContainText('INVALID_DMN_MODEL');
    await expect(xmlTextarea).toHaveValue(invalidDmnPayload);

    // 5. Importa arquivo .dmn válido, salva v1 e exporta arquivo .dmn
    const importedXml = `<?xml version="1.0" encoding="UTF-8"?>
<dmn:definitions xmlns:dmn="https://www.omg.org/spec/DMN/20230324/MODEL/"
  id="_e2e_import"
  name="CreditoE2E"
  namespace="${dmnNamespace}">
  <dmn:inputData id="_in_score" name="score"/>
  <dmn:decision id="_dec_risco" name="RiscoFinal">
    <dmn:literalExpression id="_expr_risco"><dmn:text>"BAIXO"</dmn:text></dmn:literalExpression>
  </dmn:decision>
</dmn:definitions>`;

    await page.setInputFiles('input[aria-label="Importar arquivo .dmn"]', {
      name: 'modelo-credito.dmn',
      mimeType: 'application/xml',
      buffer: Buffer.from(importedXml, 'utf8'),
    });

    await expect(page.getByRole('status')).toContainText("Arquivo 'modelo-credito.dmn' importado");
    await expect(xmlTextarea).toHaveValue(/RiscoFinal/);

    await page.getByRole('button', { name: 'Salvar rascunho' }).click();
    await expect(page.getByRole('status')).toContainText('Rascunho DMN salvo com sucesso na versão 1.');
    await expect(page.getByLabel('Resumo do rascunho DMN')).toContainText('RiscoFinal');
    await expect(page.getByLabel('Resumo do rascunho DMN')).toContainText('score');

    const [download] = await Promise.all([
      page.waitForEvent('download'),
      page.getByRole('button', { name: 'Exportar .dmn' }).click(),
    ]);
    expect(download.suggestedFilename()).toBe(`${dmnKey}.dmn`);
  });
});
