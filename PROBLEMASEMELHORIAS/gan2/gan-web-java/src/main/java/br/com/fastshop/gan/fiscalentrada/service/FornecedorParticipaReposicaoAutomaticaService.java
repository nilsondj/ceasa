package br.com.fastshop.gan.fiscalentrada.service;

import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code fornedi()} (`gan_467.prg:57660-57692`) — só fornecedores com um
 * {@code EDIGER} cujo {@code EXECUTOR = "EDIFAT"} (o motor que calcula e gera pedido, não o motor
 * "EDI" de relatório) podem ter parametrização de {@code EDICPG} gravada. Mensagem literal ao
 * recusar: "O fornecedor "+pCodFor+" nao participa do ressuprimento automatico.". Ver
 * docs-claude/business-rules/09c-edi-reposicao-automatica.md, seção "EDIGER".
 */
@Service
public class FornecedorParticipaReposicaoAutomaticaService {

    private static final String EXECUTOR_REPOSICAO_AUTOMATICA = "EDIFAT";

    public boolean participa(String executorEdiGer) {
        return EXECUTOR_REPOSICAO_AUTOMATICA.equals(executorEdiGer);
    }
}
