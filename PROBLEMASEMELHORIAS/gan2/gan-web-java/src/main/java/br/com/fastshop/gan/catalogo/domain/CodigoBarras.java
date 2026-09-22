package br.com.fastshop.gan.catalogo.domain;

import br.com.fastshop.gan.estoque.domain.Produto;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code ECADBAR} no legado — cadastro de código de barras (EAN) vinculado a um
 * produto. Ver docs-claude/business-rules/06a-cadastro-produto-mat.md, seção "EAN / Código de
 * Barras".
 *
 * <p><b>Simplificação deliberada desta primeira versão:</b> modela apenas o EAN principal de
 * consumo (relação 1:1 com {@link Produto}). O legado permite múltiplos códigos de barras por
 * produto (unidade, até 8 "caixas master" — regras 0072/0108/0109 do validador MDM, código de
 * barras "bruto" vs. "oficial" via {@code CBARRA}/{@code CODBAR}) — não replicado aqui; ver
 * {@code CodigoBarrasService} para a citação completa e o que fica de fora.
 */
@Entity
@Table(name = "codigo_barras", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"produto_fabricante", "produto_codigo"})
})
@Getter
@Setter
@NoArgsConstructor
public class CodigoBarras {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumns({
            @JoinColumn(name = "produto_fabricante", referencedColumnName = "fabricante"),
            @JoinColumn(name = "produto_codigo", referencedColumnName = "codigo")
    })
    private Produto produto;

    /** ECADBAR.CODBAR — EAN "oficial" do produto, 13 dígitos. */
    @Column(name = "codigo_ean", nullable = false, unique = true, length = 14)
    private String codigoEan;

    /** ECADBAR.CODBARFS — EAN interno Fast Shop (prefixo fixo "78999999"), gerado quando o
     *  fornecedor não fornece um EAN próprio — ver {@code CodigoBarrasService#gerarEanInterno}. */
    @Column(name = "codigo_ean_fastshop", length = 14)
    private String codigoEanFastShop;

    /** ECADBAR.CVALID. */
    @Column(nullable = false)
    private boolean validado;

    @Column(length = 20)
    private String usuario;

    @Column(name = "data_cadastro", nullable = false)
    private LocalDateTime dataCadastro;
}
