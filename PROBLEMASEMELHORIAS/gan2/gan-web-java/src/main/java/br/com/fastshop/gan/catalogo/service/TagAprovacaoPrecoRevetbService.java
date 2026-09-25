package br.com.fastshop.gan.catalogo.service;

import org.springframework.stereotype.Service;

/**
 * A tag de auditoria automática {@code BAPROV} gravada por {@code revetb.prg}. Ver
 * docs-claude/business-rules/06c-custo-reposicao-preco.md, seção "revetb.prg", item 7.
 *
 * <p><b>Achado 🔴 herdado, não resolvido por este serviço</b>: "Nenhuma trava de alçada humana
 * (aprovação manual por valor/percentual) foi encontrada nos arquivos lidos" pela Fase 2 —
 * {@code BAPROV} é só uma tag informativa de auditoria, não um gate de aprovação. Confirmar com
 * o time de negócio antes de assumir que a formação de preço é 100% automática (já listado nos
 * "Próximos passos" do README como um dos 3 casos confirmados de aprovação automática sem gate
 * humano, junto de {@code edifat.prg}/Financeiro e {@code rtabelaE}/Preços).
 *
 * <p><b>Precedência entre as condições não confirmada pela Fase 2</b>: a leitura documenta cada
 * caso separadamente, sem deixar explícito o que acontece quando mais de uma condição é
 * verdadeira ao mesmo tempo — a ordem abaixo (promocional recalculado → margem bate piso →
 * filial/tabela 75/76 → padrão) é a ordem em que os trechos aparecem no código-fonte lido, não
 * uma prioridade confirmada.
 */
@Service
public class TagAprovacaoPrecoRevetbService {

    private static final String TAG_PROMOCIONAL_RECALCULADO = "ok_cf.M";
    private static final String TAG_MARGEM_BATE_PISO = "gan";
    private static final String TAG_FILIAL_TABELA_75_76 = "ok";
    private static final String TAG_PADRAO = "AUTOMATICO";

    /**
     * @param baprovVazio                     {@code BAPROV} ainda não preenchido
     * @param precoPromocionalRecalculado     preço promocional foi recalculado nesta execução
     * @param margemLiquidaBateComPiso        {@code bmargl == ppz3} — margem líquida bate
     *                                        exatamente com o piso calculado
     * @param filialOuTabela75Ou76            filial ou tabela é {@code "75"}/{@code "76"}
     * @return a tag a gravar, ou {@code null} quando nenhuma condição se aplica (não sobrescrever
     *         o valor existente)
     */
    public String determinarTag(boolean baprovVazio, boolean precoPromocionalRecalculado,
                                 boolean margemLiquidaBateComPiso, boolean filialOuTabela75Ou76) {
        if (precoPromocionalRecalculado) {
            return TAG_PROMOCIONAL_RECALCULADO;
        }
        if (margemLiquidaBateComPiso) {
            return TAG_MARGEM_BATE_PISO;
        }
        if (!baprovVazio) {
            return null;
        }
        if (filialOuTabela75Ou76) {
            return TAG_FILIAL_TABELA_75_76;
        }
        return TAG_PADRAO;
    }
}
