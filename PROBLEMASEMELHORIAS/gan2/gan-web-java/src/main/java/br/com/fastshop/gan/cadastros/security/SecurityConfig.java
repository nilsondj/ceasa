package br.com.fastshop.gan.cadastros.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Substitui a autenticação legada (LE_CRIPTO — cifra reversível, achado 🔴 da Fase 2) por
 * BCrypt + JWT stateless.
 */
@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Sem isso, o Spring Security usa o padrão implícito (Http403ForbiddenEntryPoint)
                // para requisição sem token nenhum, misturando "não autenticado" (401) com "sem
                // permissão" (403) — achado confirmado por SecurityConfigIT. REST convencional
                // distingue os dois; aqui não há login por formulário/HTTP Basic para justificar
                // a omissão de um entry point explícito.
                .exceptionHandling(handling -> handling.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/login").permitAll()
                        .requestMatchers("/api/cep/**").permitAll()
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/api/usuarios/minha-senha").authenticated()
                        .requestMatchers("/api/pessoas/**").hasAnyRole("VENDEDOR", "GERENTE", "ADMIN")
                        .requestMatchers("/api/usuarios/**").hasRole("ADMIN")
                        // Movimentar/reservar estoque é mais sensível que só consultar — exige
                        // papel operacional específico. Ver docs-claude/business-rules/03a-...
                        .requestMatchers(HttpMethod.POST, "/api/estoque/movimentos", "/api/estoque/reservas/**")
                            .hasAnyRole("LOGISTICA", "GERENTE", "ADMIN")
                        .requestMatchers("/api/estoque/**", "/api/produtos/**")
                            .hasAnyRole("VENDEDOR", "LOGISTICA", "GERENTE", "ADMIN")
                        // Aprovação de ficha e cancelamento de ORM são mais sensíveis que abrir
                        // ficha/adicionar item — exigem papel de alçada. Ver
                        // docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Regras de
                        // aprovação / alçada") e AprovacaoTrocaService.
                        .requestMatchers(HttpMethod.POST, "/api/trocas/*/aprovacao")
                            .hasAnyRole("GERENTE", "SAC", "CORPORATIVO", "ADMIN")
                        .requestMatchers("/api/trocas/**")
                            .hasAnyRole("VENDEDOR", "SAC", "GERENTE", "LOGISTICA", "ADMIN")
                        // Ciclo de vida de produto (fora de linha/substituído) e código de
                        // barras são operações de cadastro central — restritas a quem cuida do
                        // catálogo, não a qualquer vendedor. Ver
                        // docs-claude/business-rules/06a-cadastro-produto-mat.md.
                        .requestMatchers("/api/catalogo/**")
                            .hasAnyRole("CATALOGO", "GERENTE", "ADMIN")
                        // Réguas de parâmetro são configuração transversal usada por todo o GAN —
                        // consulta é liberada para quem opera vendas/PDV, mas gravar um novo valor
                        // (equivalente a F_Grava_Valor_Regua) exige papel de gerência/administração,
                        // já que uma régua mal configurada afeta comissão de todos os vendedores.
                        // Ver docs-claude/business-rules/05b-comissao-regua-extrato.md.
                        .requestMatchers(HttpMethod.PUT, "/api/comissoes/reguas/**")
                            .hasAnyRole("GERENTE", "ADMIN")
                        .requestMatchers("/api/comissoes/**")
                            .hasAnyRole("VENDEDOR", "GERENTE", "ADMIN")
                        // Liberação de crédito, baixa e transferência de titularidade movem
                        // dinheiro/crédito do cliente — restrito a quem opera o financeiro,
                        // nunca aberto a qualquer papel de venda. Ver
                        // docs-claude/business-rules/07a-contas-receber-liberacao-credito.md.
                        .requestMatchers("/api/financeiro/**")
                            .hasAnyRole("FINANCEIRO", "GERENTE", "ADMIN")
                        // Parâmetros de filial e geração de numeração fiscal são configuração de
                        // infraestrutura sensível — no legado, restrito a TI (_desenv/_suporte),
                        // nunca a qualquer usuário de cadastro/venda. Ver
                        // docs-claude/business-rules/08a-parametros-sparamto.md.
                        .requestMatchers("/api/parametros/**").hasRole("ADMIN")
                        // Ficha técnica de assistência é operada por SAC/logística, não por
                        // qualquer vendedor. Ver
                        // docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md.
                        .requestMatchers("/api/assistencia-tecnica/**")
                            .hasAnyRole("SAC", "LOGISTICA", "GERENTE", "ADMIN")
                        // Parametrização fiscal de PIS/COFINS na entrada — mesmo nível de
                        // sensibilidade de /api/parametros/**.
                        .requestMatchers("/api/fiscal-entrada/**").hasAnyRole("GERENTE", "ADMIN")
                        // Fiscal Saída decide impostos/canal de emissão de NF — mesmo nível de
                        // sensibilidade de /api/fiscal-entrada/**, nunca aberto a vendedor comum.
                        // Ver docs-claude/business-rules/02-fiscal-saida-indice.md.
                        .requestMatchers("/api/fiscal-saida/**").hasAnyRole("GERENTE", "ADMIN")
                        // Aprovação de normativo interno é restrita a Excelência Operacional/
                        // aprovadores técnicos designados, não a qualquer usuário — ver
                        // docs-claude/business-rules/10c-crm-correios-normativos-diversos.md.
                        .requestMatchers("/api/normativos/**").hasAnyRole("GERENTE", "ADMIN")
                        // Extração de dados de marketing/CRM é operada pelo CEC (Centro de
                        // Encantamento do Cliente) — ver
                        // docs-claude/business-rules/10c-crm-correios-normativos-diversos.md.
                        .requestMatchers("/api/crm/**").hasAnyRole("GERENTE", "ADMIN")
                        // Pontos de campanha do vendedor (Match Point/Sony/Clube) são consultados e
                        // debitados no fluxo normal de PDV pelo próprio vendedor — ver
                        // docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md.
                        .requestMatchers("/api/rh/pontos-vendedor/**")
                            .hasAnyRole("VENDEDOR", "GERENTE", "ADMIN")
                        // Liberação de hora extra fora da janela de tolerância e o expurgo físico
                        // de marcações exigem papel de gerência (substituindo a lista hardcoded de
                        // grupos do legado — ver LiberacaoHeService). A checagem de acesso/consulta
                        // e a autoliberação dentro da janela de tolerância ficam abertas a qualquer
                        // funcionário autenticado, já que o TAC se aplica a todo o quadro, não só a
                        // um papel de negócio específico.
                        .requestMatchers(HttpMethod.POST, "/api/rh/ponto/liberacoes-he/gerente",
                                "/api/rh/ponto/marcacoes/expurgo")
                            .hasAnyRole("GERENTE", "ADMIN")
                        .requestMatchers("/api/rh/ponto/**").authenticated()
                        // Fabricante, operadora de celular, objeto postal e controle de arquivo
                        // EDI-frete são parametrização/operação de retaguarda logística, não
                        // telas de vendedor — ver
                        // docs-claude/business-rules/10c-crm-correios-normativos-diversos.md.
                        .requestMatchers("/api/diversos/**").hasAnyRole("LOGISTICA", "GERENTE", "ADMIN")
                        // Ficha de homologação e código de barras são cadastro de produto
                        // (aprovação multi-departamental), não atendimento de balcão — mesmo
                        // papel de /api/catalogo/**. Ver
                        // docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md.
                        .requestMatchers("/api/lista-casamento/fichas-homologacao/**",
                                "/api/lista-casamento/codigos-barras/**")
                            .hasAnyRole("CATALOGO", "GERENTE", "ADMIN")
                        // Lista de Casamento é operada por vendedor/atendente no balcão — ver
                        // docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md.
                        .requestMatchers("/api/lista-casamento/**").hasAnyRole("VENDEDOR", "GERENTE", "ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
