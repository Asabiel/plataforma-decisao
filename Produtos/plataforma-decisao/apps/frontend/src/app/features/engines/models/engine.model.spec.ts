import {
  ENGINE_KEY_PATTERN,
  FIELD_NAME_PATTERN,
  findDuplicateFieldNames,
} from './engine.model';

describe('engine.model', () => {
  it('RN-001: deve validar exatamente formato slug-case com âncoras de início e fim em ENGINE_KEY_PATTERN', () => {
    expect(ENGINE_KEY_PATTERN.test('elegibilidade-credito-v1')).toBe(true);
    expect(ENGINE_KEY_PATTERN.test('motor1')).toBe(true);

    expect(ENGINE_KEY_PATTERN.test(' elegibilidade-credito')).toBe(false);
    expect(ENGINE_KEY_PATTERN.test('elegibilidade-credito ')).toBe(false);
    expect(ENGINE_KEY_PATTERN.test('-motor')).toBe(false);
    expect(ENGINE_KEY_PATTERN.test('motor-')).toBe(false);
    expect(ENGINE_KEY_PATTERN.test('motor--credito')).toBe(false);
    expect(ENGINE_KEY_PATTERN.test('Motor')).toBe(false);
  });

  it('RN-002: deve validar exatamente identificadores entre 1 e 64 chars com âncoras em FIELD_NAME_PATTERN', () => {
    expect(FIELD_NAME_PATTERN.test('a')).toBe(true);
    expect(FIELD_NAME_PATTERN.test('score_Serasa_1')).toBe(true);
    expect(FIELD_NAME_PATTERN.test(`a${'b'.repeat(63)}`)).toBe(true);

    expect(FIELD_NAME_PATTERN.test(`a${'b'.repeat(64)}`)).toBe(false);
    expect(FIELD_NAME_PATTERN.test('1campo')).toBe(false);
    expect(FIELD_NAME_PATTERN.test(' campo')).toBe(false);
    expect(FIELD_NAME_PATTERN.test('campo ')).toBe(false);
    expect(FIELD_NAME_PATTERN.test('campo-1')).toBe(false);
  });

  it('RN-002: deve detectar duplicidades case-insensitive ignorando nomes em branco', () => {
    const duplicates = findDuplicateFieldNames(['  ', '', 'score', ' SCORE ', 'rendaMensal']);
    expect(duplicates.size).toBe(1);
    expect(duplicates.has('score')).toBe(true);
    expect(duplicates.has('')).toBe(false);

    expect(findDuplicateFieldNames(['', '   ']).size).toBe(0);
  });
});
