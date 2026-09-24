package br.com.fastshop.gan.rh.ponto.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

/**
 * {@code autorizadoPorGerente} é resolvido por quem chama (mesmo padrão de
 * {@code TriagemRequest.usuarioComPermissaoAlterarTriagem} no módulo Assistência Técnica) — esta
 * reescrita não modela a lista hardcoded de grupos do legado ({@code GTE.REGION}/{@code SGANGER}
 * por filial); o endpoint em si já é restrito a papéis de gerência via {@code SecurityConfig}.
 */
public record LiberarHePorGerenteRequest(@NotBlank String cracha, @NotBlank String filial,
                                          @NotNull LocalDateTime agora, @NotNull @Positive Integer minutosAdicionais,
                                          boolean autorizadoPorGerente) {
}
