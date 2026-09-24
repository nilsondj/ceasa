package br.com.fastshop.gan.listacasamento.service;

import br.com.fastshop.gan.listacasamento.domain.SaldoCredito;

/**
 * Porta para o serviço externo de Gestão de Créditos ("GC", projeto RFS35955), acessado no legado
 * via fila de mensagens {@code MQOperacaoGC()} (`lcasam.prg:7912-7920` e outros) — hoje a fonte de
 * verdade real para saldo, bloqueio e extrato da Lista de Casamento. Ver
 * docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seção 1.
 *
 * <p><b>Sem implementação nesta versão</b> — o protocolo de mensageria completo (schema, retry,
 * timeout) está fora do código-fonte deste repositório (ponto de validação humana #9 da Fase 2).
 * Esta interface define o contrato mínimo consumido pelos serviços deste módulo; uma implementação
 * real precisa ser fornecida por quem integrar com o GC.
 */
public interface GestaoCreditosClient {

    /** {@code "BS"} — balance/saldo disponível da conta de crédito da lista. */
    SaldoCredito consultarSaldo(String contaCredito);

    /** {@code "AC"} — abertura de conta de crédito para uma lista nova ou migrada; retorna o id da conta. */
    String abrirConta(Long codigoLista, String codigoNoivo, String codigoNoiva, String usuario);

    /** {@code "BQ"}. */
    void bloquear(String contaCredito, String motivo);

    /** {@code "DQ"}. */
    void desbloquear(String contaCredito, String motivo);
}
