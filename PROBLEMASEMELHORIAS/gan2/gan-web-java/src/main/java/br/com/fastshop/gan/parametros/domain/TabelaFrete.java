package br.com.fastshop.gan.parametros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code ETABFRETE} — parametrização do frete cobrado do cliente na venda, por
 * empresa/filial/tabela/tipo de transporte, com percentual e mínimo em R$ separados para linha
 * branca vs. demais linhas. Ver {@code TabelaFreteService}/{@code CalcFreteService} e
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seções 1.1-1.2.
 *
 * <p>{@link #FILIAL_CORINGA}/{@link #TABELA_CORINGA} = {@code "**"} no legado, usados na cascata
 * de busca em ordem de especificidade decrescente (ver {@code TabelaFreteService#buscar}).
 */
@Entity
@Table(name = "tabela_frete")
@Getter
@Setter
@NoArgsConstructor
public class TabelaFrete {

    public static final String CORINGA = "**";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "empresa", nullable = false)
    private Integer empresa;

    @Column(name = "filial", nullable = false, length = 2)
    private String filial;

    @Column(name = "tabela", nullable = false, length = 2)
    private String tabela;

    @Column(name = "tipo_transporte", nullable = false, length = 3)
    private String tipoTransporte;

    /** {@code LINHALB} — percentual para linha branca. */
    @Column(name = "percentual_linha_branca", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualLinhaBranca = BigDecimal.ZERO;

    /** {@code LINLBMIN} — mínimo em R$ para linha branca. */
    @Column(name = "minimo_linha_branca", nullable = false, precision = 14, scale = 2)
    private BigDecimal minimoLinhaBranca = BigDecimal.ZERO;

    /** {@code LINHAOLD} — percentual para as demais linhas. */
    @Column(name = "percentual_outras_linhas", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualOutrasLinhas = BigDecimal.ZERO;

    /** {@code LINOLDMIN} — mínimo em R$ para as demais linhas. */
    @Column(name = "minimo_outras_linhas", nullable = false, precision = 14, scale = 2)
    private BigDecimal minimoOutrasLinhas = BigDecimal.ZERO;

    public boolean todosCamposZerados() {
        return percentualLinhaBranca.signum() == 0 && minimoLinhaBranca.signum() == 0
                && percentualOutrasLinhas.signum() == 0 && minimoOutrasLinhas.signum() == 0;
    }
}
