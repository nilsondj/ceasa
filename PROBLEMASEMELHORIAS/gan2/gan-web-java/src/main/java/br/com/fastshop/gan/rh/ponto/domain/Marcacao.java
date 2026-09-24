package br.com.fastshop.gan.rh.ponto.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code RHPONTO} — uma marcação de ponto eletrônico (entrada/saída/intervalo),
 * importada via arquivo do terminal TAC. Ver {@code ImportacaoMarcacaoService} e
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.3.
 *
 * <p><b>Hora armazenada como minutos desde a meia-noite</b> — o legado grava {@code HORA}
 * numericamente (`Str(hora,10,0)`); a Fase 2 não confirma a unidade exata (segundos vs. HHMMSS),
 * então esta reescrita padroniza em minutos desde a meia-noite (0-1439), suficiente para todas as
 * comparações de intervalo/jornada lidas no legado.
 */
@Entity
@Table(name = "marcacao_ponto")
@Getter
@Setter
@NoArgsConstructor
public class Marcacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cracha", nullable = false, length = 10)
    private String cracha;

    @Column(name = "data", nullable = false)
    private LocalDate data;

    /** Minutos desde a meia-noite (0-1439). */
    @Column(name = "hora", nullable = false)
    private Integer hora;

    @Column(name = "tipo", nullable = false, length = 5)
    private String tipo;

    @Column(name = "descartada", nullable = false)
    private boolean descartada;

    @Column(name = "observacao", length = 100)
    private String observacao;

    public Marcacao(String cracha, LocalDate data, Integer hora, String tipo) {
        this.cracha = cracha;
        this.data = data;
        this.hora = hora;
        this.tipo = tipo;
    }
}
