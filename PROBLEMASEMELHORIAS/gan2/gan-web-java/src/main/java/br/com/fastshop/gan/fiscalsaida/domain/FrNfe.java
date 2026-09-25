package br.com.fastshop.gan.fiscalsaida.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FR_NFE} — tabela de controle central do ciclo de vida do documento fiscal
 * eletrônico, chave {@code ENT_SAI + KEYDOC_ORI}. Ver
 * docs-claude/data-model/01-fiscal-saida.md § FR_NFE e
 * docs-claude/business-rules/02c-sefaz-cancelamento-monitoramento.md.
 *
 * <p>Escopo desta leva: os campos que sustentam a proteção contra sobrescrita de status
 * autorizado, a consistência de cancelamento e a reconciliação de cancelamento órfão. Os campos
 * de inutilização por faixa ({@code FINUTNFE}, tabela separada) e o payload XML/protocolo
 * completo ficam fora — ver README.
 */
@Entity
@Table(name = "fr_nfe", uniqueConstraints = @UniqueConstraint(columnNames = {"ent_sai", "keydoc_ori"}))
@Getter
@Setter
@NoArgsConstructor
public class FrNfe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code ENT_SAI} — {@code "S"} saída, {@code "E"} entrada. */
    @Column(name = "ent_sai", nullable = false, length = 1)
    private String entSai;

    /** {@code KEYDOC_ORI}. */
    @Column(name = "keydoc_ori", nullable = false, length = 20)
    private String keydocOri;

    @Column(name = "chave_nf", length = 44)
    private String chaveNf;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatusFrNfe status = StatusFrNfe.AGUARDANDO_RETORNO;

    /** {@code STAT_CANC} — {@code "0"} aguardando, {@code "1"} cancelada, {@code "2"} erro. */
    @Column(name = "stat_canc", length = 1)
    private String statCanc;

    /** {@code STAT_INUT} — mesmo domínio de {@link #statCanc}. */
    @Column(name = "stat_inut", length = 1)
    private String statInut;

    @Column(name = "prot_canc", length = 20)
    private String protCanc;

    @Column(name = "dtenv_canc")
    private LocalDate dataEnvioCancelamento;

    @Column(name = "hrenv_canc")
    private LocalTime horaEnvioCancelamento;

    @Column(name = "dtenv_inut")
    private LocalDate dataEnvioInutilizacao;

    /** {@code JUST_CANC} — mínimo 15 caracteres, ver {@code ConsistenciaCancelamentoSaidaService}. */
    @Column(name = "just_canc", length = 260)
    private String justificativaCancelamento;

    @Column(name = "motivocanc", length = 300)
    private String motivoCancelamento;

    @Column(name = "ultimaobs", length = 500)
    private String ultimaObservacao;

    @Column(name = "data_ret")
    private LocalDate dataRetorno;

    @Column(name = "hora_ret")
    private LocalTime horaRetorno;

    @Column(name = "emissao")
    private LocalDateTime emissao;
}
