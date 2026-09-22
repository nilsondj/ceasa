package br.com.fastshop.gan.trocas.domain;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

/**
 * Bloco de avaliação física do produto devolvido — corresponde aos campos {@code RAV_*}/
 * {@code RET_*} de {@code FTROCAS} no legado (lacre, embalagem, avaria, mau uso). Ver
 * docs-claude/data-model/03-trocas-devolucoes-garantias.md#ftrocas e
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Regra residual").
 *
 * <p>Cada campo é {@link Boolean} (não {@code boolean} primitivo) porque {@code null}
 * representa "ainda não avaliado" — distinto de {@code false}. {@link #isCompleta()} decide se
 * o checklist já pode ser submetido a {@code RegraElegibilidadeService}.
 */
@Embeddable
@Getter
@Setter
public class AvaliacaoProduto {

    /** Produto lacrado (RAV_LACRE/RET_LACRE). */
    private Boolean lacrado;

    /** Embalagem original presente (RAV_EMBAL/RET_EMBAL). */
    private Boolean embalagemCompleta;

    /** Kit completo — acessórios/manuais presentes (RAV_COMPL/RET_COMPL). */
    private Boolean completo;

    /** Avaria física constatada (RAV_AVARIA/RET_AVARIA). */
    private Boolean avariado;

    /** Cliente usou o produto / mau uso constatado (RAV_USOU) — o legado usa o mesmo campo
     *  tanto para "o cliente já usou" (bloqueia trocas por erro do lojista) quanto para "mau
     *  uso confirmado" (bloqueia a avaliação física residual); replicado aqui como um único
     *  campo pelo mesmo motivo. */
    private Boolean usado;

    /** Defeito funcional constatado (RTF_DEF). */
    private Boolean defeitoFuncional;

    public boolean isCompleta() {
        return lacrado != null && embalagemCompleta != null && completo != null
                && avariado != null && usado != null;
    }
}
