package br.com.fastshop.gan.rh.ponto.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code RHCFGTAC} — parâmetros de jornada/consistência de ponto associados a um
 * ou mais cargos via {@code RHCADCARGO->CODCFGTAC}. Ver {@code ConsistenciaPontoService} e
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.7.
 */
@Entity
@Table(name = "configuracao_tac")
@Getter
@Setter
@NoArgsConstructor
public class ConfiguracaoTac {

    @Id
    @Column(name = "codigo", length = 20)
    private String codigo;

    @Column(name = "max_horas_dia_minutos", nullable = false)
    private Integer maxHorasDiaMinutos;

    @Column(name = "max_hora_extra_dia_minutos", nullable = false)
    private Integer maxHoraExtraDiaMinutos;

    /** {@code INT_LIB_HE} — janela de autoliberação, em segundos (padrão legado: 1800 = 30 min). */
    @Column(name = "intervalo_autoliberacao_segundos", nullable = false)
    private Integer intervaloAutoliberacaoSegundos = 1800;

    @Column(name = "almoco_obrigatorio", nullable = false)
    private boolean almocoObrigatorio;

    @Column(name = "min_almoco_minutos")
    private Integer minAlmocoMinutos;

    /** {@code int_min_pt} — janela de descarte de marcações próximas, em segundos (padrão: 900). */
    @Column(name = "intervalo_descarte_segundos", nullable = false)
    private Integer intervaloDescarteSegundos = 900;

    public ConfiguracaoTac(String codigo) {
        this.codigo = codigo;
    }
}
