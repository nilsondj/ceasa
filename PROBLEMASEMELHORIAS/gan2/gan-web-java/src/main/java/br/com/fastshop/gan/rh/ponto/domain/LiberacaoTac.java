package br.com.fastshop.gan.rh.ponto.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code RHLIBTAC} — uma exceção/liberação ao controle de ponto (tipo {@code TAC},
 * por filial ou por funcionário) ou uma liberação pontual de hora extra (tipo {@code HEX}). Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.4.
 *
 * <p>Para tipo {@code TAC}: {@link #getFilial()} preenchido = exceção por filial, {@link
 * #getCracha()} preenchido = exceção por funcionário; {@link #isLiberaTac()} carrega o resultado
 * da regra (pode liberar {@code true} ou reforçar {@code false} — replicado literalmente do campo
 * {@code TAC} do legado). Para tipo {@code HEX}: {@link #getHoraInicioMinutos()}/{@link
 * #getHoraFimMinutos()} delimitam a janela liberada.
 */
@Entity
@Table(name = "liberacao_tac")
@Getter
@Setter
@NoArgsConstructor
public class LiberacaoTac {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 10)
    private TipoLiberacaoTac tipo;

    @Column(name = "filial", length = 2)
    private String filial;

    @Column(name = "cracha", length = 10)
    private String cracha;

    @Column(name = "data_inicio", nullable = false)
    private LocalDate dataInicio;

    @Column(name = "data_fim")
    private LocalDate dataFim;

    /** Só para tipo HEX. Minutos desde a meia-noite. */
    @Column(name = "hora_inicio_minutos")
    private Integer horaInicioMinutos;

    @Column(name = "hora_fim_minutos")
    private Integer horaFimMinutos;

    /** Só para tipo TAC — resultado da regra (libera ou reforça a exigência). */
    @Column(name = "libera_tac")
    private Boolean liberaTac;

    @Column(name = "motivo", length = 200)
    private String motivo;

    @Column(name = "data_config", nullable = false)
    private LocalDateTime dataConfig;

    @Column(name = "usuario_config", nullable = false, length = 40)
    private String usuarioConfig;

    public boolean vigenteEm(LocalDate data) {
        return !dataInicio.isAfter(data) && (dataFim == null || !dataFim.isBefore(data));
    }

    public boolean cobreHorario(int minutosDoDia) {
        return horaInicioMinutos != null && horaFimMinutos != null
                && minutosDoDia >= horaInicioMinutos && minutosDoDia <= horaFimMinutos;
    }
}
