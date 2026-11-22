import {
  KIE_DMN_MAX_BYTES,
  buildStarterDmnXml,
  getUtf8ByteLength,
  hasDisallowedXmlConstructs,
} from './kie-dmn-draft.model';

describe('kie-dmn-draft.model', () => {
  it('deve calcular tamanho UTF-8 corretamente considerando caracteres multibyte e constante 512 KB', () => {
    expect(KIE_DMN_MAX_BYTES).toBe(512 * 1024);
    expect(getUtf8ByteLength('abc')).toBe(3);
    expect(getUtf8ByteLength('çã')).toBe(4);
  });

  it('deve detectar declarações DOCTYPE e ENTITY para proteção defensiva client-side', () => {
    expect(hasDisallowedXmlConstructs('<definitions/>')).toBe(false);
    expect(hasDisallowedXmlConstructs('<?xml version="1.0"?><!DOCTYPE foo><definitions/>')).toBe(true);
    expect(hasDisallowedXmlConstructs('<?xml version="1.0"?><!entity xxe "val"><definitions/>')).toBe(true);
  });

  it('deve gerar XML DMN 1.5 base escapando atributos e usando fallback se vazio', () => {
    const escaped = buildStarterDmnXml('credito-dmn', 'https://example.org/dmn?a=1&b=2', 'Credito "PF" <Teste>');
    expect(escaped).toContain('xmlns="https://www.omg.org/spec/DMN/20230324/MODEL/"');
    expect(escaped).toContain('namespace="https://example.org/dmn?a=1&amp;b=2"');
    expect(escaped).toContain('name="Credito &quot;PF&quot; &lt;Teste&gt;"');
    expect(escaped).toContain('<decision id="_dec_resultado" name="Classificacao">');
    expect(escaped).toContain('<dmndi:DMNDiagram');

    const fallback = buildStarterDmnXml('meu-motor', '   ', '   ');
    expect(fallback).toContain('name="meu-motor"');
    expect(fallback).toContain('namespace="https://plataforma-decisao.local/dmn/meu-motor"');
  });
});
