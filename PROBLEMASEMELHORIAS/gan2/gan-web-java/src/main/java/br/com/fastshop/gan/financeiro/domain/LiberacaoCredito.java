package br.com.fastshop.gan.financeiro.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code FLIBCRED} no legado — autorização de uso de um crédito de
 * devolução por alçada, chave Empresa+Filial+NumeroDocumento+Série. Ver
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md, seção "Efetivação da
 * liberação (LiberarCredito)".
 *
 * <p><b>Correção deliberada</b>: o legado apaga e reinsere o registro a cada liberação
 * (equivalente ao que {@code LiberacaoCreditoService#liberar} faz aqui); esta reescrita não
 * replica o retorno "sucesso no primeiro título encontrado" do legado (`Exit` após o primeiro
 * match) — cada chamada opera sobre um {@link TituloReceber} específico, não uma varredura.
 */
@Entity
@Table(name = "liberacao_credito", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"empresa", "filial", "numero_documento", "serie"})
})
@Getter
@Setter
@NoArgsConstructor
public class LiberacaoCredito {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer empresa;

    @Column(nullable = false, length = 6)
    private String filial;

    @Column(name = "numero_documento", nullable = false, length = 10)
    private String numeroDocumento;

    @Column(nullable = false, length = 4)
    private String serie;

    @Column(name = "codigo_cliente", nullable = false, length = 10)
    private String codigoCliente;

    @Column(nullable = false, length = 4)
    private String tabela;

    /** FLIBCRED.FILLIB — {@code "TT"} = liberado para uso em qualquer filial (integração VTEX). */
    @Column(name = "filial_liberacao", nullable = false, length = 6)
    private String filialLiberacao;

    @Column(name = "usuario_liberacao", nullable = false, length = 60)
    private String usuarioLiberacao;

    @Column(name = "login_operador", length = 20)
    private String loginOperador;

    @Column(name = "data_liberacao", nullable = false)
    private LocalDateTime dataLiberacao;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valor;
}
