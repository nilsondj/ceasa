package br.com.fastshop.gan.assistenciatecnica.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a uma linha de {@code EATEC_LOG} — histórico completo de eventos/status de uma
 * {@link FichaTecnica}, gravado exclusivamente por {@code GeraLogAtService} (equivalente a
 * {@code GeraLogAT()}, o motor único de transição). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 1.2.
 */
@Entity
@Table(name = "log_ficha_tecnica")
@Getter
@Setter
@NoArgsConstructor
public class LogFicha {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    private FichaTecnica ficha;

    @Column(nullable = false)
    private int sequencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private EventoFicha evento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private StatusFicha status;

    @Column(length = 250)
    private String observacao;

    @Column(name = "data_inicio", nullable = false)
    private LocalDateTime dataInicio;

    /** Fechada quando a próxima ocorrência é gravada, ou imediatamente quando
     *  {@code status == ENCERRADA} (a ocorrência "nasce e morre no mesmo instante" —
     *  `ganlib2.prg:76828-76832`). */
    @Column(name = "data_fim")
    private LocalDateTime dataFim;

    @Column(length = 60)
    private String usuario;
}
