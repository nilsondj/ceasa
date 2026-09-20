package br.com.fastshop.gan.cadastros.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a ULTSENHAS no sistema legado — histórico de senhas usado para bloquear reuso.
 * Ver docs-claude/business-rules/01b-login-senha-seguranca.md (item 6 da política de senha).
 */
@Entity
@Table(name = "historico_senha")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class HistoricoSenha {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_codigo", nullable = false, length = 20)
    private String usuarioCodigo;

    @Column(name = "senha_hash", nullable = false)
    private String senhaHash;

    @Column(name = "data_alteracao", nullable = false)
    private LocalDateTime dataAlteracao;
}
