import {
  buildDefaultInputMap,
  formatInputFieldValue,
  formatPayloadToInputMap,
  parseDynamicInputValue,
  parseJsonObjectPayload,
  serializeFormInputsToPayload,
} from './kie-dmn-sandbox.model';

describe('kie-dmn-sandbox.model', () => {
  it('deve converter escalares, booleanos, null e coleções JSON corretamente em parseDynamicInputValue', () => {
    expect(parseDynamicInputValue('true')).toBe(true);
    expect(parseDynamicInputValue(' false ')).toBe(false);
    expect(parseDynamicInputValue(' null ')).toBeNull();
    expect(parseDynamicInputValue('780')).toBe(780);
    expect(parseDynamicInputValue('-12.345')).toBe(-12.345);
    expect(parseDynamicInputValue('["A", 1]')).toEqual(['A', 1]);
    expect(parseDynamicInputValue('{"canal":"WEB"}')).toEqual({ canal: 'WEB' });
    // Strings parcialmente numéricas ou malformadas não devem ser convertidas em número/JSON
    expect(parseDynamicInputValue('123abc')).toBe('123abc');
    expect(parseDynamicInputValue('abc123')).toBe('abc123');
    expect(parseDynamicInputValue('12.')).toBe('12.');
    expect(parseDynamicInputValue('Infinity')).toBe('Infinity');
    expect(parseDynamicInputValue('[malformed')).toBe('[malformed');
    expect(parseDynamicInputValue('{malformed}')).toBe('{malformed}');
    expect(parseDynamicInputValue('[malformed]')).toBe('[malformed]');
    expect(parseDynamicInputValue('malformed}')).toBe('malformed}');
    expect(parseDynamicInputValue('APROVADO')).toBe('APROVADO');
  });

  it('deve inicializar, serializar e reformatar mapas de inputs do formulário DMN', () => {
    const inputs = ['score', 'vip', 'perfil', ''];
    expect(buildDefaultInputMap(inputs)).toEqual({
      score: '',
      vip: '',
      perfil: '',
    });

    expect(formatInputFieldValue(undefined)).toBe('');
    expect(formatInputFieldValue(null)).toBe('null');
    expect(formatInputFieldValue('OURO')).toBe('OURO');
    expect(formatInputFieldValue(750)).toBe('750');
    expect(formatInputFieldValue(true)).toBe('true');
    expect(formatInputFieldValue([1, 2])).toBe('[1,2]');

    const payload = serializeFormInputsToPayload(
      { score: '780', vip: 'true', perfil: '   ' },
      ['score', 'vip', 'perfil', 'ausente']
    );
    expect(payload).toEqual({ score: 780, vip: true });

    expect(formatPayloadToInputMap({ score: 820, vip: false, extra: { a: 1 } }, ['score', 'vip', 'perfil'])).toEqual({
      score: '820',
      vip: 'false',
      perfil: '',
    });
  });

  it('deve validar objeto JSON de entrada rejeitando vazio, sintaxe inválida e não-objetos', () => {
    expect(parseJsonObjectPayload('   ')).toEqual({
      ok: false,
      error: 'Informe um objeto JSON válido (ex.: {}) para simular.',
    });
    expect(parseJsonObjectPayload('[1, 2, 3]')).toEqual({
      ok: false,
      error: 'O payload JSON de entrada deve ser um objeto JSON ({ campo: valor }).',
    });
    expect(parseJsonObjectPayload('null')).toEqual({
      ok: false,
      error: 'O payload JSON de entrada deve ser um objeto JSON ({ campo: valor }).',
    });
    expect(parseJsonObjectPayload('"texto"').ok).toBe(false);
    expect(parseJsonObjectPayload('{ invalido')).toEqual({
      ok: false,
      error: 'JSON inválido: verifique a sintaxe antes de executar a simulação DMN.',
    });
    expect(parseJsonObjectPayload('{"score": 780}')).toEqual({
      ok: true,
      value: { score: 780 },
    });
  });
});
