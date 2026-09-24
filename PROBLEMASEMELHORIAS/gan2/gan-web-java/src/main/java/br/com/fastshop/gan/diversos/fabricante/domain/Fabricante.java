package br.com.fastshop.gan.diversos.fabricante.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code EFABRIC} — cadastro simples de fabricante, usado como lookup
 * código→nome. Ver docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 5.
 */
@Entity
@Table(name = "fabricante")
@Getter
@Setter
@NoArgsConstructor
public class Fabricante {

    /** {@code FCOD} — primeiros 2 caracteres do código do produto identificam o fabricante. */
    @Id
    @Column(name = "codigo", length = 2)
    private String codigo;

    @Column(name = "nome", nullable = false, length = 60)
    private String nome;

    @Column(name = "bloqueado", nullable = false)
    private boolean bloqueado;

    public Fabricante(String codigo, String nome) {
        this.codigo = codigo;
        this.nome = nome;
    }
}
