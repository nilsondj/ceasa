package br.com.fastshop.gan.listacasamento.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde ao cabeçalho de {@code LSTCOBS} — Lista de Casamento. Ver
 * {@code CriacaoListaCasamentoService}/{@code BloqueioListaService} e
 * docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seções 1-2 e 9.
 *
 * <p><b>Correção deliberada em relação ao legado (achado 🔴 da Fase 2, §1)</b>: o legado tem duas
 * camadas concorrentes — o modelo fiscal local (`LSTCASAM`/`LSTCOBS`) e um microsserviço externo de
 * Gestão de Créditos ("GC") que hoje é a fonte de verdade real para saldo, bloqueio e extrato. Esta
 * reescrita **não** recalcula saldo localmente a partir dos itens — {@link #getContaCredito()}
 * (`BCONTAGC`) é a chave para consultar o saldo através de {@code GestaoCreditosClient} (porta
 * externa, sem implementação nesta versão — ver README), evitando reproduzir uma arquitetura já
 * abandonada em produção.
 */
@Entity
@Table(name = "lista_casamento")
@Getter
@Setter
@NoArgsConstructor
public class ListaCasamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code BNOIVO} — código do noivo em SCADGER. */
    @Column(name = "codigo_noivo", nullable = false, length = 20)
    private String codigoNoivo;

    /** {@code BNOIVA}. */
    @Column(name = "codigo_noiva", nullable = false, length = 20)
    private String codigoNoiva;

    @Column(name = "data_casamento", nullable = false)
    private LocalDate dataCasamento;

    /** {@code BDTENCERRA} — sempre {@code dataCasamento + 10 dias}, não editável livremente. */
    @Column(name = "data_encerramento", nullable = false)
    private LocalDate dataEncerramento;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 30)
    private StatusListaCasamento situacao = StatusListaCasamento.ATIVA;

    /** {@code BBLOQ} — espelho local, gravado só após confirmação remota do GC. */
    @Column(name = "bloqueada", nullable = false)
    private boolean bloqueada;

    /** {@code BCONTAGC} — conta de crédito no serviço externo de Gestão de Créditos. */
    @Column(name = "conta_credito", length = 40)
    private String contaCredito;

    /** {@code NCODSITE} — código da lista no site, usado por {@code CapturaAfService} (11b) para localizar o item via {@code NCODSITE+NCOD+NSEQ}. */
    @Column(name = "codigo_site", length = 20)
    private String codigoSite;

    @Column(name = "cep_entrega", length = 9)
    private String cepEntrega;
}
