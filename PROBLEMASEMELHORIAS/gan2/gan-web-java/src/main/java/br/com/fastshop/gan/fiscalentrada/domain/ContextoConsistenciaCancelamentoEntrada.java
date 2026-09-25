package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Entrada de {@code ConsistenciaCancelamentoEntradaService#validar} — todos os fatos já resolvidos
 * pelo chamador (buscas em {@code ERENT}/{@code FR_NFE}/{@code TLOJMOV}/{@code FTROCAS}), sem
 * acesso a banco dentro do serviço. Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seções 5.1 e 5.3.
 *
 * @param tipoDocumento              {@code TTIPDOC} do documento a cancelar
 * @param filialFba                  {@code ExisteFilialFBA(ffir)} — bloqueio total por filial Amazon
 * @param notaEspecificaFba          {@code NotaFba(ffir, n1, c1)} — bloqueio por nota específica FBA
 * @param filialWms                  filial está na régua {@code _wmssapfil}
 * @param confirmacaoWmsFornecida    só relevante quando {@code filialWms}; usuário confirmou o
 *                                   aviso "Este cancelamento afeta o WMS, gerar cancelamento fiscal?"
 * @param jaCancelado                {@code TCANCEL} já true
 * @param mesFiscalFechado           {@code tdtint < dDataLimite} (calculada de {@code SPARAMTO})
 * @param mesEmissaoDiferenteDoAtual regra {@code CancNotaForaMes}
 * @param emitidaInternamente        {@code TEMISINT} — só então a checagem de prazo SEFAZ se aplica
 * @param referenciaFrNfeEncontrada  existe referência em {@code FR_NFE}
 * @param emContingencia             NFe emitida em modo de contingência
 * @param emProcessamentoSefaz       NFe "em processamento" pela SEFAZ
 * @param prazoLegalExcedido         resultado de {@code PrazoCancelamentoService} (mesma regra 168h/24h da saída)
 * @param usuarioPodeIgnorarPrazo    resultado de {@code PrazoCancelamentoService#podeIgnorarPrazo}
 * @param lancadaNoCaixa             NF consta em {@code TLOJMOV} — só relevante para DV/DF/CY/N2/MD/R2
 * @param trocaVinculadaAindaAtiva   {@code FTROCAS} vinculada com {@code rcanc == 0} — só relevante
 *                                   para DV/DF/N2/MD/R2
 */
public record ContextoConsistenciaCancelamentoEntrada(
        TipoDocumentoEntrada tipoDocumento,
        boolean filialFba,
        boolean notaEspecificaFba,
        boolean filialWms,
        boolean confirmacaoWmsFornecida,
        boolean jaCancelado,
        boolean mesFiscalFechado,
        boolean mesEmissaoDiferenteDoAtual,
        boolean emitidaInternamente,
        boolean referenciaFrNfeEncontrada,
        boolean emContingencia,
        boolean emProcessamentoSefaz,
        boolean prazoLegalExcedido,
        boolean usuarioPodeIgnorarPrazo,
        boolean lancadaNoCaixa,
        boolean trocaVinculadaAindaAtiva) {
}
