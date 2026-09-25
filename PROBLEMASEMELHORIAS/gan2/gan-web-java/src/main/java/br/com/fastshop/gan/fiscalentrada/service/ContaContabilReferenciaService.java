package br.com.fastshop.gan.fiscalentrada.service;

import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Equivalente à resolução de conta contábil por prefixo de {@code REFERENCIA} em
 * {@code atualizabasectb.prg:118-132} (fila {@code FSAPCTB → FMOVCTB}). Ver
 * docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção 2.4.
 *
 * <p><b>🔴 Achado de validação humana não resolvido, replicado como está</b>: a conta usada para
 * {@code "NE"} (NF de Entrada) é **a mesma constante** usada para {@code "NS"} (NF de Saída),
 * inclusive com o comentário do código-fonte do ramo de entrada sendo uma cópia literal do
 * comentário do ramo de saída ("Conta Contabil - NF Saida (Ativo)") — não confirmado se é
 * intencional ou herança de copiar-e-colar. Confirmar com o time contábil/SAP antes de produção.
 *
 * <p><b>Sem fallback</b>: qualquer prefixo não reconhecido é **silenciosamente ignorado** pelo
 * legado — sem log, sem alerta. Replicado aqui como {@link Optional#empty()}.
 */
@Service
public class ContaContabilReferenciaService {

    private static final String CONTA_NF_SAIDA_E_ENTRADA = "11232002";
    private static final String CONTA_NF_SERVICO = "32001001";

    /**
     * @param prefixoEhServico prefixo presente na régua {@code _SERVICOS} — resolvido pelo
     *                         chamador, não por este serviço
     */
    public Optional<String> resolverConta(String prefixo, boolean prefixoEhServico) {
        if ("NS".equals(prefixo) || "NE".equals(prefixo)) {
            return Optional.of(CONTA_NF_SAIDA_E_ENTRADA);
        }
        if (prefixoEhServico) {
            return Optional.of(CONTA_NF_SERVICO);
        }
        return Optional.empty();
    }
}
