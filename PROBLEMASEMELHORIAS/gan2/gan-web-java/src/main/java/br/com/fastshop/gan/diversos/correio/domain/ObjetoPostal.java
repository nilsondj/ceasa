package br.com.fastshop.gan.diversos.correio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FCORREIO} — um objeto postal (SEDEX/PAC) pré-cadastrado e, quando em uso,
 * vinculado a um documento de expedição. Ver {@code ReservaObjetoPostalService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 2.
 *
 * <p><b>Simplificação deliberada</b>: o legado usa {@code SNUMREG} como chave física única (order
 * 1), mesmo permitindo (por comentário RFS5888) que o **mesmo número de objeto exista em filiais
 * diferentes** — a rotina de cadastro varre manualmente todos os registros com aquele `SNUMREG`
 * procurando a filial certa. Esta reescrita torna a chave lógica explícita: {@link
 * #getNumeroSequencial()} + {@link #getFilialObjeto()} juntos identificam um objeto, sem
 * necessidade de varredura.
 */
@Entity
@Table(name = "objeto_postal")
@Getter
@Setter
@NoArgsConstructor
public class ObjetoPostal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code SNUMREG}. */
    @Column(name = "numero_sequencial", nullable = false)
    private Long numeroSequencial;

    /** {@code SFILOBJ} — filial proprietária do objeto. */
    @Column(name = "filial_objeto", nullable = false, length = 2)
    private String filialObjeto;

    /** {@code STIPO} — "S" = SEDEX regular, "E" = E-SEDEX. */
    @Column(name = "tipo", nullable = false, length = 2)
    private String tipo;

    @Column(name = "codigo_objeto", length = 20)
    private String codigoObjeto;

    @Column(name = "validade")
    private LocalDate validade;

    @Column(name = "empresa")
    private Integer empresa;

    @Column(name = "filial", length = 2)
    private String filial;

    /** 0 = disponível (mesma convenção do legado, {@code SNUMDOC=0}). */
    @Column(name = "numero_documento", nullable = false)
    private Long numeroDocumento = 0L;

    @Column(name = "serie", length = 3)
    private String serie;

    @Column(name = "data")
    private LocalDate data;

    @Column(name = "romaneio")
    private Long romaneio;

    @Column(name = "peso", precision = 10, scale = 3)
    private BigDecimal peso;

    @Column(name = "valor", precision = 14, scale = 2)
    private BigDecimal valor;

    public boolean disponivel() {
        return numeroDocumento == 0;
    }
}
