package br.com.fastshop.gan.comissoes.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code GANREGUA} no legado — mecanismo transversal de parâmetros
 * chave ({@code RVAR}) / lista-de-valores ({@code RVALOR}, um registro por valor). Ver
 * docs-claude/business-rules/05b-comissao-regua-extrato.md, seção "O mecanismo Régua (GANREGUA)".
 *
 * <p><b>Simplificação deliberada:</b> o legado mantém uma tabela "gêmea" {@code GREGUA} gravada em
 * paralelo por convenção manual de código (não trigger/replicação), cuja necessidade não foi
 * confirmada como ativa — não portada aqui (ver {@code ReguaService}).
 */
@Entity
@Table(name = "regua_valor")
@Getter
@Setter
@NoArgsConstructor
public class ReguaValor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** GANREGUA.RVAR — nome do parâmetro, ex. {@code "_srv_automacao"}. */
    @Column(nullable = false, length = 20)
    private String chave;

    /** GANREGUA.RVALOR — um dos possíveis valores daquela chave. */
    @Column(nullable = false, length = 255)
    private String valor;

    public ReguaValor(String chave, String valor) {
        this.chave = chave;
        this.valor = valor;
    }
}
