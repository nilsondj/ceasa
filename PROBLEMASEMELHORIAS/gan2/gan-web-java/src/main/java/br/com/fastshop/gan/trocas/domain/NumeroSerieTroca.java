package br.com.fastshop.gan.trocas.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FTROCAS_D} no legado — número(s) de série dos produtos devolvidos/
 * trocados na ficha (obrigatório para eletrônicos/eletrodomésticos rastreáveis). Ver
 * docs-claude/data-model/03-trocas-devolucoes-garantias.md#ftrocas_d.
 *
 * <p>O legado mantém um índice global {@code DCODPRO+DNRSERIE} (sem empresa/ficha) para
 * impedir que o mesmo número de série seja capturado em duas fichas diferentes
 * simultaneamente — replicado aqui como uma checagem em
 * {@code TrocaService#capturarNumeroSerie}, não como constraint única de banco (um número de
 * série pode legitimamente reaparecer numa ficha futura, depois que a ficha anterior for
 * finalizada ou cancelada — uma unique constraint bloquearia esse caso válido).
 */
@Entity
@Table(name = "troca_numero_serie")
@Getter
@Setter
@NoArgsConstructor
public class NumeroSerieTroca {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "troca_id", nullable = false)
    private Troca troca;

    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    @Column(name = "numero_serie", nullable = false, length = 40)
    private String numeroSerie;

    @Column(length = 20)
    private String usuario;

    @Column(name = "data_captura")
    private LocalDateTime dataCaptura;
}
