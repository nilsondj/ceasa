package br.com.fastshop.gan.listacasamento.integracao.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code LSTSTATUS} — fila outbox GAN→Site de eventos de status de AF.
 * Gravado por {@code GravaStatusAF()} (`ganlib3.prg:1115-1165`), drenado por {@code GeraStatusAF()}
 * (`internet.prg:5602-5662`). Ver
 * docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seções 2.1 e 2.7.
 *
 * <p><b>Correções deliberadas em relação ao legado</b> (achados 🔴 da Fase 2, §2.4-2.6 e §5.1-5.3):
 * <ul>
 *   <li>{@link #isEnviado()} só é marcado {@code true} após confirmação real de sucesso do envio —
 *       o legado marca {@code ENVIADO='S'} incondicionalmente, mesmo em falha de rede/timeout
 *       (`internet.prg:5616-5619,5640-5645`), descartando o retorno de {@code GeraXML()}.</li>
 *   <li>{@link #getTentativasEnvio()}/{@link #getDataUltimaTentativa()} implementam um retry real
 *       dentro da própria fila — o legado delega retry a {@code pend_gan} via {@code GeraProcPend()},
 *       mas esse mecanismo é explicitamente desativado para este tipo de XML ({@code "AUTO_FAT"}) por
 *       {@code monitorlc.prg:1427-1432}, que apenas descarta as pendências em vez de reprocessá-las.</li>
 *   <li>O expurgo por idade ({@link br.com.fastshop.gan.listacasamento.integracao.service.ExpurgoStatusAfService})
 *       só remove registros já {@link #isEnviado()}, ao contrário do legado que apaga por idade
 *       independentemente do status de envio (`internet.prg:5622,5652-5660`), o que perde eventos
 *       falhos silenciosamente em até 30 dias.</li>
 * </ul>
 *
 * <p>{@link #getOrigemAf()} é mantido como {@code String} livre, não enum — a Fase 2 (§2.2) encontrou
 * uma divergência entre o valor documentado na Fase 1 (`"S"`=Site) e o valor real usado pelo código de
 * negócio (`"E"`=veio do site, `"G"`=gerado manualmente no GAN); confirmar o valor real de produção
 * (`aforigin`) é uma validação de negócio pendente (ver README), não assumida aqui.
 */
@Entity
@Table(name = "registro_status_af")
@Getter
@Setter
@NoArgsConstructor
public class RegistroStatusAf {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "item_lista_id", nullable = false)
    private Long itemListaId;

    @Column(name = "codigo_lista_site")
    private String codigoListaSite;

    @Column(name = "codigo_produto_site")
    private String codigoProdutoSite;

    /** {@code SEQUENCIA} — sequência do item dentro da lista. */
    @Column(name = "sequencia")
    private Integer sequencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 60)
    private StatusEventoAf status;

    @Column(name = "descricao_produto", length = 200)
    private String descricaoProduto;

    @Column(name = "valor_unitario", precision = 15, scale = 2)
    private BigDecimal valorUnitario;

    /** {@code CODIGO_PEDIDO_GAN}. */
    @Column(name = "codigo_pedido_gan")
    private Long codigoPedidoGan;

    /** {@code PRESENTEADOR} — {@code SCADGER->RNOM} do presenteador. */
    @Column(name = "presenteador", length = 100)
    private String presenteador;

    @Column(name = "codigo_nf_venda")
    private Long codigoNfVenda;

    @Column(name = "filial", length = 4)
    private String filial;

    @Column(name = "serie", length = 4)
    private String serie;

    @Column(name = "data_nf_venda")
    private LocalDate dataNfVenda;

    /** {@code CODIGO_AF}. */
    @Column(name = "af")
    private Long af;

    /** {@code ORIGEM_AF} — ver Javadoc da classe sobre a divergência "S" vs. "E". */
    @Column(name = "origem_af", length = 1)
    private String origemAf;

    @Column(name = "data_autorizacao")
    private LocalDate dataAutorizacao;

    @Column(name = "hora_autorizacao")
    private LocalTime horaAutorizacao;

    @Column(name = "data_entrega")
    private LocalDate dataEntrega;

    @Column(name = "data_criacao", nullable = false)
    private LocalDateTime dataCriacao;

    @Column(name = "enviado", nullable = false)
    private boolean enviado;

    @Column(name = "data_envio")
    private LocalDateTime dataEnvio;

    @Column(name = "tentativas_envio", nullable = false)
    private int tentativasEnvio;

    @Column(name = "data_ultima_tentativa")
    private LocalDateTime dataUltimaTentativa;
}
