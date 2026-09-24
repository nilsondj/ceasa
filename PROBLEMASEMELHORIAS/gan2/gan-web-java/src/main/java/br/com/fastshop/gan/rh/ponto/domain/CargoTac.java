package br.com.fastshop.gan.rh.ponto.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Subconjunto de {@code RHCADCARGO} relevante ao controle de ponto: se o cargo está sujeito a TAC
 * e, se sim, qual {@link ConfiguracaoTac} usar. Um cargo novo vindo do RM começa com {@code TAC =
 * false} por padrão (`rhintegrator.prg:126`) — fora do controle até ser marcado explicitamente.
 * Ver docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seções 1.2 e 1.5.
 */
@Entity
@Table(name = "cargo_tac")
@Getter
@Setter
@NoArgsConstructor
public class CargoTac {

    @Id
    @Column(name = "codigo_cargo", length = 20)
    private String codigoCargo;

    @Column(name = "sujeito_tac", nullable = false)
    private boolean sujeitoTac = false;

    @Column(name = "codigo_configuracao_tac", length = 20)
    private String codigoConfiguracaoTac;

    public CargoTac(String codigoCargo) {
        this.codigoCargo = codigoCargo;
    }
}
