package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a GANSENHA no sistema legado — usuário com acesso ao GAN.
 * Ver docs-claude/data-model/06-cadastros-cliente-fornecedor-geografia.md#gansenha e
 * docs-claude/business-rules/01b-login-senha-seguranca.md.
 *
 * <p><b>Mudança deliberada de segurança em relação ao legado:</b> {@link #senhaHash} guarda um
 * hash BCrypt real (via {@code PasswordEncoder}), não a cifra de César reversível
 * ({@code LE_CRIPTO}) usada em {@code ganlib1.prg}. Ver achado 🔴 em
 * docs-claude/business-rules/00-cadastros-indice.md — não reintroduzir esse esquema.
 * A migração de senhas existentes do legado precisa de uma rotina one-off que force troca de
 * senha no primeiro login (não é possível re-hashear uma cifra reversível como se fosse um
 * hash — o valor legado não pode ser reaproveitado como BCrypt).
 */
@Entity
@Table(name = "usuario")
@Getter
@Setter
@NoArgsConstructor
public class Usuario {

    /** Login do usuário (GANSENHA.SCODIGO). */
    @Id
    @Column(name = "codigo", nullable = false, length = 20)
    private String codigo;

    @Column(name = "nome_real", length = 100)
    private String nomeReal;

    @Column(name = "senha_hash", nullable = false)
    private String senhaHash;

    /** Grupo de acesso (GANSENHA.SGRP), ex.: "VENDEDOR". Ponto de partida para os papéis
     *  (roles) do Spring Security — ver SecurityConfig. */
    @Column(name = "grupo", length = 30)
    private String grupo;

    @Column(name = "cargo", length = 60)
    private String cargo;

    @Column(name = "cargo_rh_codigo")
    private Integer cargoRhCodigo;

    @Column(name = "cracha")
    private Integer cracha;

    @Column(name = "desligado", nullable = false)
    private boolean desligado;

    @Column(name = "email", length = 150)
    private String email;

    @Column(name = "empresa_codigo")
    private Integer empresaCodigo;

    @Column(name = "filial", length = 6)
    private String filial;

    @Column(name = "data_ultimo_acesso")
    private LocalDateTime dataUltimoAcesso;

    @Column(name = "data_ultima_alteracao_senha")
    private LocalDate dataUltimaAlteracaoSenha;
}
