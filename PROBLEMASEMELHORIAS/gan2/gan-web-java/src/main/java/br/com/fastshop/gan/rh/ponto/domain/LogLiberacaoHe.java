package br.com.fastshop.gan.rh.ponto.domain;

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
 * Corresponde a {@code RHLOGTAC} — trilha de auditoria de uma liberação de hora extra
 * (`TAC_GeraLog`, `ganlib3.prg:54760`). O envio de e-mail associado no legado está desabilitado
 * por código morto (`if .f. //lEnvEmail`) e não é portado.
 */
@Entity
@Table(name = "log_liberacao_he")
@Getter
@Setter
@NoArgsConstructor
public class LogLiberacaoHe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cracha", nullable = false, length = 10)
    private String cracha;

    @Column(name = "filial", length = 2)
    private String filial;

    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;

    @Column(name = "usuario_liberador", nullable = false, length = 40)
    private String usuarioLiberador;

    @Column(name = "minutos_liberados", nullable = false)
    private Integer minutosLiberados;

    @Column(name = "autoliberacao", nullable = false)
    private boolean autoliberacao;

    public LogLiberacaoHe(String cracha, String filial, LocalDateTime dataHora, String usuarioLiberador,
                           Integer minutosLiberados, boolean autoliberacao) {
        this.cracha = cracha;
        this.filial = filial;
        this.dataHora = dataHora;
        this.usuarioLiberador = usuarioLiberador;
        this.minutosLiberados = minutosLiberados;
        this.autoliberacao = autoliberacao;
    }
}
