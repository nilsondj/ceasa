package br.com.fastshop.gan.parametros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code DIASIMPRM} no legado — prazo de antecedência (em dias) para
 * emissão/impressão de remessa, um valor por dia da semana da data de entrega, por filial CD. Ver
 * {@code PrazoRemessaService} (equivalente a {@code busca_prazo_remessa}) e
 * docs-claude/business-rules/08d-natureza-operacao-calendario.md, seção "Dias de Impressão de
 * Remessa".
 *
 * <p><b>Simplificação deliberada</b>: não modela a coluna homônima {@code DIASIMPRM.DIASIMPRM}
 * ("prazo geral de antecedência") — a Fase 2 confirmou que esse campo específico **nunca** foi
 * gravado com valor diferente de zero em nenhuma versão histórica do arquivo-fonte (o `GET` da
 * tela que o preenchia está comentado há várias revisões); é lido em outro lugar do sistema mas o
 * resultado é sempre equivalente a comparar contra a data de hoje. Ver decisão de design no
 * README antes de decidir se esse campo precisa existir no sistema novo.
 */
@Entity
@Table(name = "prazo_remessa_filial")
@Getter
@Setter
@NoArgsConstructor
public class PrazoRemessaFilial {

    @Id
    @Column(length = 6)
    private String filial;

    @Column(nullable = false)
    private int domingo;

    @Column(nullable = false)
    private int segunda;

    @Column(nullable = false)
    private int terca;

    @Column(nullable = false)
    private int quarta;

    @Column(nullable = false)
    private int quinta;

    @Column(nullable = false)
    private int sexta;

    @Column(nullable = false)
    private int sabado;
}
