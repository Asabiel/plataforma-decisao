import {
  allowedOperatorsForType,
  formatTypedValue,
  parseTypedValue,
  resolveInputFieldType,
} from './rule-draft.model';

describe('rule-draft.model', () => {
  it('RN-012: deve retornar apenas os operadores compatíveis com cada FieldType', () => {
    expect(allowedOperatorsForType('STRING')).toEqual(['EQUALS', 'NOT_EQUALS', 'CONTAINS', 'IN']);
    expect(allowedOperatorsForType('NUMBER')).toEqual([
      'EQUALS',
      'NOT_EQUALS',
      'GREATER_THAN',
      'GREATER_OR_EQUAL',
      'LESS_THAN',
      'LESS_OR_EQUAL',
      'IN',
    ]);
    expect(allowedOperatorsForType('BOOLEAN')).toEqual(['EQUALS', 'NOT_EQUALS']);
    expect(allowedOperatorsForType('LIST')).toEqual(['CONTAINS', 'EQUALS', 'NOT_EQUALS']);
  });

  it('deve resolver FieldType de um campo de entrada com fallback STRING', () => {
    const inputs = [
      { name: 'idade', type: 'NUMBER' as const, required: true, description: null },
      { name: 'vip', type: 'BOOLEAN' as const, required: false, description: null },
    ];
    expect(resolveInputFieldType('idade', inputs)).toBe('NUMBER');
    expect(resolveInputFieldType('vip', inputs)).toBe('BOOLEAN');
    expect(resolveInputFieldType('ausente', inputs)).toBe('STRING');
  });

  it('RN-012: deve converter e formatar valores tipados escalares e listas (IN / LIST)', () => {
    // NUMBER e diferenciação estrita entre NUMBER e STRING
    expect(parseTypedValue('21', 'NUMBER', 'GREATER_OR_EQUAL')).toBe(21);
    expect(parseTypedValue('  42.5  ', 'NUMBER', 'EQUALS')).toBe(42.5);
    expect(parseTypedValue('', 'NUMBER', 'EQUALS')).toBe('');
    expect(parseTypedValue('abc', 'NUMBER', 'EQUALS')).toBe('abc');
    expect(parseTypedValue('007', 'STRING', 'EQUALS')).toBe('007');
    expect(parseTypedValue('  SP  ', 'STRING', 'EQUALS')).toBe('SP');

    // BOOLEAN
    expect(parseTypedValue('true', 'BOOLEAN', 'EQUALS')).toBe(true);
    expect(parseTypedValue('false', 'BOOLEAN', 'EQUALS')).toBe(false);

    // Operador IN com trim e descarte de tokens vazios
    expect(parseTypedValue('SP, , RJ, ', 'STRING', 'IN')).toEqual(['SP', 'RJ']);
    expect(parseTypedValue('10, , 20.5', 'NUMBER', 'IN')).toEqual([10, 20.5]);
    expect(parseTypedValue('   ', 'STRING', 'IN')).toEqual([]);

    // FieldType LIST (CONTAINS vs EQUALS/NOT_EQUALS + auto-detecção escalar)
    expect(parseTypedValue('OURO', 'LIST', 'CONTAINS')).toBe('OURO');
    expect(parseTypedValue('42', 'LIST', 'CONTAINS')).toBe(42);
    expect(parseTypedValue('-10', 'LIST', 'CONTAINS')).toBe(-10);
    expect(parseTypedValue('-5.25', 'LIST', 'CONTAINS')).toBe(-5.25);
    expect(parseTypedValue('123abc', 'LIST', 'CONTAINS')).toBe('123abc');
    expect(parseTypedValue('abc123', 'LIST', 'CONTAINS')).toBe('abc123');
    expect(parseTypedValue('12.a', 'LIST', 'CONTAINS')).toBe('12.a');
    expect(parseTypedValue('', 'LIST', 'CONTAINS')).toBe('');
    expect(parseTypedValue('true', 'LIST', 'CONTAINS')).toBe(true);
    expect(parseTypedValue('false', 'LIST', 'CONTAINS')).toBe(false);
    expect(parseTypedValue('A, , B, ', 'LIST', 'EQUALS')).toEqual(['A', 'B']);
    expect(parseTypedValue('   ', 'LIST', 'EQUALS')).toEqual([]);

    // Formatação para exibição na UI
    expect(formatTypedValue(null)).toBe('');
    expect(formatTypedValue(undefined)).toBe('');
    expect(formatTypedValue(['SP', 'RJ'])).toBe('SP, RJ');
    expect(formatTypedValue(1500)).toBe('1500');
    expect(formatTypedValue(false)).toBe('false');
  });
});
