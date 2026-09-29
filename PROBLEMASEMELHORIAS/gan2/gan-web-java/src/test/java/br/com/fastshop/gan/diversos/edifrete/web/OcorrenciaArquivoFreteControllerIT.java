package br.com.fastshop.gan.diversos.edifrete.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.diversos.edifrete.domain.ArquivoIntegracaoFrete;
import br.com.fastshop.gan.diversos.edifrete.domain.OcorrenciaArquivoFrete;
import br.com.fastshop.gan.diversos.edifrete.repository.ArquivoIntegracaoFreteRepository;
import br.com.fastshop.gan.diversos.edifrete.repository.OcorrenciaArquivoFreteRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Teste de comportamento de negócio para {@code OcorrenciaArquivoFreteController} — fecha,
 * junto com {@code FiscalSaidaControllerIT}, os 47 controllers do projeto.
 *
 * <p>Serve também de teste de regressão para o bug real já corrigido em
 * {@code ContagemOcorrenciaService} (padrão de entidade desanexada confirmado pela auditoria
 * dedicada de 47 controllers, mesma classe do bug em {@code ReservaController.liberar}): sem
 * {@code @Transactional(readOnly = true)} no serviço, a busca de {@code OcorrenciaArquivoFrete}
 * roda numa transação própria que fecha antes de o método retornar, e o acesso subsequente a
 * {@code ocorrencia.getArquivo()} (associação {@code @ManyToOne} lazy) lança
 * {@code LazyInitializationException}. O teste usa {@code TestTransaction} para forçar a mesma
 * fronteira de transação real que existiria em produção — a leitura das entidades e a chamada do
 * controller em transações genuinamente separadas — em vez de confiar no
 * {@code @Transactional} de classe do teste, que mascararia esse tipo de bug (ver
 * {@code CadastrosControllerIT}/{@code TrocaControllerIT} para a mesma armadilha documentada
 * antes nesta sessão).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class OcorrenciaArquivoFreteControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private ArquivoIntegracaoFreteRepository arquivoRepository;

    @Autowired
    private OcorrenciaArquivoFreteRepository ocorrenciaRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo("LOGISTICA");
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    @Test
    void contarPorNfEmTransacoesSeparadasContaOsArquivosDeOcorrenciaValidos() throws Exception {
        String token = token("EDI01");

        ArquivoIntegracaoFrete arquivo1 = new ArquivoIntegracaoFrete();
        arquivo1.setChave("CHAVE0001EDIFRETETEST01");
        arquivo1.setEmpresa(1);
        arquivo1.setFilial("14");
        arquivo1.setCodigoArquivo("00003");
        arquivoRepository.saveAndFlush(arquivo1);

        ArquivoIntegracaoFrete arquivo2 = new ArquivoIntegracaoFrete();
        arquivo2.setChave("CHAVE0002EDIFRETETEST02");
        arquivo2.setEmpresa(1);
        arquivo2.setFilial("14");
        arquivo2.setCodigoArquivo("00003");
        arquivoRepository.saveAndFlush(arquivo2);

        OcorrenciaArquivoFrete ocorrencia1 = new OcorrenciaArquivoFrete();
        ocorrencia1.setArquivo(arquivo1);
        ocorrencia1.setCodigoEvento("OC001");
        ocorrencia1.setNumeroNf("700001");
        ocorrenciaRepository.saveAndFlush(ocorrencia1);

        OcorrenciaArquivoFrete ocorrencia2 = new OcorrenciaArquivoFrete();
        ocorrencia2.setArquivo(arquivo2);
        ocorrencia2.setCodigoEvento("OC002");
        ocorrencia2.setNumeroNf("700001");
        ocorrenciaRepository.saveAndFlush(ocorrencia2);

        // Evento excluído (não conta) e filial não habilitada (não conta).
        ArquivoIntegracaoFrete arquivoNaoHabilitado = new ArquivoIntegracaoFrete();
        arquivoNaoHabilitado.setChave("CHAVE0003EDIFRETETEST03");
        arquivoNaoHabilitado.setEmpresa(1);
        arquivoNaoHabilitado.setFilial("99");
        arquivoNaoHabilitado.setCodigoArquivo("00003");
        arquivoRepository.saveAndFlush(arquivoNaoHabilitado);
        OcorrenciaArquivoFrete ocorrenciaFilialNaoHabilitada = new OcorrenciaArquivoFrete();
        ocorrenciaFilialNaoHabilitada.setArquivo(arquivoNaoHabilitado);
        ocorrenciaFilialNaoHabilitada.setCodigoEvento("OC003");
        ocorrenciaFilialNaoHabilitada.setNumeroNf("700001");
        ocorrenciaRepository.saveAndFlush(ocorrenciaFilialNaoHabilitada);

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/diversos/edi-frete/ocorrencias/contagem")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"numerosNf":["700001","700002"],"filiaisHabilitadas":["14"]}
                                    """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$['700001']").value(2))
                    .andExpect(jsonPath("$['700002']").value(0));
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            ocorrenciaRepository.deleteAll(java.util.List.of(ocorrencia1, ocorrencia2, ocorrenciaFilialNaoHabilitada));
            arquivoRepository.deleteAll(java.util.List.of(arquivo1, arquivo2, arquivoNaoHabilitado));
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void contarPorNfComListaDeNfsVaziaRetorna400() throws Exception {
        String token = token("EDI02");

        mockMvc.perform(post("/api/diversos/edi-frete/ocorrencias/contagem")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numerosNf":[],"filiaisHabilitadas":["14"]}
                                """))
                .andExpect(status().isBadRequest());
    }
}
