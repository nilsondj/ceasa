package br.com.fastshop.gan.listacasamento.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code LSTLOG} — log de bloqueio/desbloqueio de lista, equivalente ao {@code
 * INSERT INTO LSTLOG} de {@code LC_BLOQUEIO()} (`lcasam.prg:8647,8715`).
 */
@Entity
@Table(name = "log_bloqueio_lista")
@Getter
@Setter
@NoArgsConstructor
public class LogBloqueioLista {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lista_id", nullable = false)
    private Long listaId;

    /** {@code "BQ"}/{@code "DQ"}. */
    @Column(name = "operacao", nullable = false, length = 2)
    private String operacao;

    @Column(name = "data", nullable = false)
    private LocalDateTime data;

    @Column(name = "login", nullable = false, length = 40)
    private String login;

    @Column(name = "motivo", nullable = false, length = 200)
    private String motivo;

    public LogBloqueioLista(Long listaId, String operacao, LocalDateTime data, String login, String motivo) {
        this.listaId = listaId;
        this.operacao = operacao;
        this.data = data;
        this.login = login;
        this.motivo = motivo;
    }
}
