package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import org.springframework.stereotype.Service;

/**
 * Determina se um cliente é "contribuinte" de ICMS para fins de aplicação de ICMS-ST/DIFAL —
 * equivalente a {@code IsContribuinte(cPessoa, cInsc, lFlag_rme, lPaf)} (`ganlib4.prg:72015-72044`).
 * Ver docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 3.1/8.2, e
 * docs-claude/business-rules/01a-cliente-fornecedor-credito.md, seção "IsContribuinte".
 *
 * <p><b>Resolução do bloqueador de merge conflict documentado na Fase 2</b>: três documentos
 * (00-cadastros-indice.md, 01a, 02-fiscal-saida-indice.md) flagraram um marcador de conflito de
 * merge CVS não resolvido no código-fonte desta função (`=======`/`>>>>>>> 1.722` em
 * `ganlib4.prg:72469,72473`, convivendo com duas assinaturas quase idênticas — uma com parâmetro
 * {@code lRevenda}, outra sem) e recomendaram não portar a lógica sem confirmação do time fiscal.
 * A leitura direta do código-fonte atual (`ganlib4.prg:72015-72044`, sem qualquer marcador de
 * conflito) confirma o que o próprio documento 01a já havia concluído por semântica da linguagem:
 * em Harbour, **a última declaração de uma função sobrepõe as anteriores** — a segunda assinatura
 * (sem {@code lRevenda}) é a que efetivamente executa em produção; a primeira e os marcadores de
 * merge são resíduo morto de um merge malfeito que nunca foi limpo, não uma ambiguidade de
 * comportamento em tempo de execução. Esta implementação replica exatamente essa versão vigente —
 * não há duas leituras possíveis a escolher entre si, ao contrário do que os documentos de nível
 * mais alto sugeriam antes desta implementação existir.
 *
 * <p>{@link #operadorLogistico} substitui a checagem de {@code FiliaisOpLog()}/
 * {@code getfilialsparamto()} (`ganlib4.prg:72495-72500`, DMND0001872) — resolvida pelo chamador,
 * não recalculada aqui (módulo de Parâmetros, fora do escopo desta classe).
 */
@Service
public class IsContribuinteService {

    /**
     * @param tipoPessoa         PF ou PJ
     * @param inscricaoEstadual  usada apenas no modo PAF
     * @param isento             {@code SCADGER->RME} — {@code true} quando o cliente PJ está
     *                           marcado como isento/não contribuinte
     * @param modoPaf            {@code lPaf} — modo usado por integrações fiscais (PAF-ECF) para
     *                           não rejeitar nota; muda o critério de "contribuinte" de
     *                           {@code !isento} para "possui IE preenchida e não contém 'ISE'"
     * @param operadorLogistico  exceção hardcoded (DMND0001872): força {@code true} quando o
     *                           cliente é PJ associado a uma filial de Operador Logístico
     */
    public boolean isContribuinte(TipoPessoa tipoPessoa, String inscricaoEstadual, boolean isento,
                                   boolean modoPaf, boolean operadorLogistico) {
        boolean pessoaJuridica = tipoPessoa == TipoPessoa.JURIDICA;
        boolean resultado;
        if (!modoPaf) {
            resultado = pessoaJuridica && !isento;
        } else {
            boolean inscricaoValida = inscricaoEstadual != null && !inscricaoEstadual.isBlank()
                    && !inscricaoEstadual.toUpperCase().contains("ISE");
            resultado = pessoaJuridica && inscricaoValida;
        }
        if (pessoaJuridica && operadorLogistico) {
            resultado = true;
        }
        return resultado;
    }
}
