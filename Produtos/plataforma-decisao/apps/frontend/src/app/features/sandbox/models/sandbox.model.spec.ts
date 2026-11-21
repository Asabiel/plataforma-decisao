import { InputFieldDto } from '../../engines/models/engine.model';
import {
  buildInitialFormValues,
  formatPayloadToFormValues,
  serializeFormToPayload,
  tryParseJsonInput,
} from './sandbox.model';

describe('sandbox.model', () => {
  const inputFields: readonly InputFieldDto[] = [
    { name: 'idade', type: 'NUMBER', required: true, description: null },
    { name: 'uf', type: 'STRING', required: true, description: null },
    { name: 'ativo', type: 'BOOLEAN', required: true, description: null },
    { name: 'clienteVip', type: 'BOOLEAN', required: false, description: null },
    { name: 'tags', type: 'LIST', required: false, description: null },
    { name: 'scoreOpcional', type: 'NUMBER', required: false, description: null },
  ];

  it('deve construir valores iniciais de formulário conforme required e FieldType', () => {
    expect(buildInitialFormValues(inputFields)).toEqual({
      idade: '0',
      uf: '',
      ativo: 'false',
      clienteVip: '',
      tags: '',
      scoreOpcional: '',
    });
  });

  it('deve serializar formulário tipado omitindo campos em branco e parseando NUMBER/BOOLEAN/LIST', () => {
    const payload = serializeFormToPayload(
      {
        idade: '28',
        uf: 'SP',
        ativo: 'true',
        clienteVip: '  ',
        tags: 'OURO, , 100, true, false',
        scoreOpcional: 'invalido',
      },
      inputFields
    );

    expect(payload).toEqual({
      idade: 28,
      uf: 'SP',
      ativo: true,
      tags: ['OURO', 100, true, false],
      scoreOpcional: 'invalido',
    });
    expect('clienteVip' in payload).toBe(false);
  });

  it('deve converter payload JSON para strings de formulário e validar sintaxe JSON estrita', () => {
    expect(
      formatPayloadToFormValues(
        {
          idade: 30,
          uf: 'MG',
          ativo: false,
          tags: ['A', 10],
          clienteVip: null,
        },
        inputFields
      )
    ).toEqual({
      idade: '30',
      uf: 'MG',
      ativo: 'false',
      clienteVip: '',
      tags: 'A, 10',
      scoreOpcional: '',
    });

    expect(tryParseJsonInput('   ')).toEqual({
      ok: false,
      error: 'Informe um objeto JSON válido (ex.: {}) para simular.',
    });
    expect(tryParseJsonInput('{bad')).toEqual({
      ok: false,
      error: 'JSON inválido: verifique a sintaxe antes de continuar.',
    });
    expect(tryParseJsonInput('[1, 2]')).toEqual({
      ok: false,
      error: 'O payload JSON de entrada deve ser um objeto JSON ({ campo: valor }).',
    });
    expect(tryParseJsonInput('null')).toEqual({
      ok: false,
      error: 'O payload JSON de entrada deve ser um objeto JSON ({ campo: valor }).',
    });
    expect(tryParseJsonInput('{"idade": 28}')).toEqual({
      ok: true,
      value: { idade: 28 },
    });
  });
});
