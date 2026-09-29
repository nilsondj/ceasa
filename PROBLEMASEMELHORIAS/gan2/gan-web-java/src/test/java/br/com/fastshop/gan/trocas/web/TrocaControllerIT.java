package br.com.fastshop.gan.trocas.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.NumeroSerieTrocaRepository;
import br.com.fastshop.gan.trocas.repository.OrdemColetaRepository;
import br.com.fastshop.gan.trocas.repository.TrocaItemRepository;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import com.fasterxml.jackson.databind.JsonNode;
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
 * Regressão dos bugs encontrados pela auditoria dedicada em {@code TrocaController.adicionarItem}
 * / {@code capturarNumeroSerie} (acesso a {@code troca.getItens()}/{@code getNumerosSerie()},
 * associações {@code @OneToMany} LAZY, numa ficha buscada fora de transação) e em
 * {@code OrdemColetaController.cancelar} (mesmo padrão sobre {@code ordem.getTroca()}). Corrigidos
 * com métodos {@code *PorId} que buscam e mutam na mesma transação (mesmo padrão já usado em
 * {@code ReservaEstoqueService#liberarPorId}). Usa {@link TestTransaction} para reproduzir a
 * fronteira real de produção entre a abertura da ficha e as chamadas seguintes — sem isso, o
 * {@code @Transactional} da classe de teste manteria tudo na mesma sessão física e mascararia o
 * bug (mesma disciplina de {@code CadastrosControllerIT}/{@code EstoqueControllerIT}).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@AutoConfigureMockMvc
@Transactional
class TrocaControllerIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private TrocaRepository trocaRepository;

    @Autowired
    private TrocaItemRepository trocaItemRepository;

    @Autowired
    private NumeroSerieTrocaRepository numeroSerieTrocaRepository;

    @Autowired
    private OrdemColetaRepository ordemColetaRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String token(String codigo, String grupo) {
        Usuario usuario = new Usuario();
        usuario.setCodigo(codigo);
        usuario.setNomeReal("Usuário " + codigo);
        usuario.setSenhaHash(passwordEncoder.encode("Senha@123"));
        usuario.setGrupo(grupo);
        usuario.setFilial("14");
        usuario.setDesligado(false);
        usuarioRepository.saveAndFlush(usuario);
        return jwtService.gerarToken(codigo);
    }

    private long abrirFicha(String token, int empresaCodigo, String nfNumero, String subtipo) throws Exception {
        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(empresaCodigo, "14"));
        empresa.setNome("Filial para teste de troca " + empresaCodigo);
        empresaRepository.saveAndFlush(empresa);

        String corpo = """
                {"empresaCodigo":%d,"empresaFilial":"14","nfNumero":"%s","nfSerie":"01",
                 "nfFilial":"14","nfDataEmissao":"2026-05-01","nfDataExpedicao":"2026-05-02",
                 "nfDataEntrega":"2026-05-03","codigoCliente":"CLI0099","subtipo":"%s",
                 "notaFiscalFba":false}
                """.formatted(empresaCodigo, nfNumero, subtipo);
        String resposta = mockMvc.perform(post("/api/trocas")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(resposta).get("id").asLong();
    }

    @Test
    void adicionarItemPersisteDeVerdadeEntreTransacoesSeparadas() throws Exception {
        String token = token("TROCA01", "VENDEDOR");
        long trocaId = abrirFicha(token, 10, "300001", "TROCA_NF_NAO_EXPEDIDA");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/trocas/" + trocaId + "/itens")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"codigoProduto":"97000000000020","valorUnitario":150.00,
                                     "quantidade":1,"quantidadeOriginalNf":1}
                                    """))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.codigoProdutoOriginal").value("97000000000020"));

            TestTransaction.start();
            assertThat(trocaItemRepository.findByTroca(trocaRepository.findById(trocaId).orElseThrow()))
                    .extracting("codigoProdutoOriginal")
                    .containsExactly("97000000000020");
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            trocaItemRepository.findByTroca(trocaRepository.findById(trocaId).orElseThrow())
                    .forEach(trocaItemRepository::delete);
            trocaRepository.deleteById(trocaId);
            empresaRepository.deleteById(new EmpresaId(10, "14"));
            usuarioRepository.deleteById("TROCA01");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void capturarNumeroSeriePersisteDeVerdadeEntreTransacoesSeparadas() throws Exception {
        String token = token("TROCA02", "VENDEDOR");
        long trocaId = abrirFicha(token, 11, "300002", "TROCA_NF_NAO_EXPEDIDA");

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/trocas/" + trocaId + "/numeros-serie")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"codigoProduto":"97000000000021","numeroSerie":"SN-IT-0001"}
                                    """))
                    .andExpect(status().isCreated());

            TestTransaction.start();
            assertThat(numeroSerieTrocaRepository.findByTroca(trocaRepository.findById(trocaId).orElseThrow()))
                    .extracting("numeroSerie")
                    .containsExactly("SN-IT-0001");
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            numeroSerieTrocaRepository.findByTroca(trocaRepository.findById(trocaId).orElseThrow())
                    .forEach(numeroSerieTrocaRepository::delete);
            trocaRepository.deleteById(trocaId);
            empresaRepository.deleteById(new EmpresaId(11, "14"));
            usuarioRepository.deleteById("TROCA02");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    @Test
    void cancelarOrdemColetaPersisteDeVerdadeEntreTransacoesSeparadas() throws Exception {
        String token = token("TROCA03", "VENDEDOR");
        long trocaId = abrirFicha(token, 12, "300003", "TROCA_COM_COLETA");

        String respostaOrdem = mockMvc.perform(post("/api/trocas/" + trocaId + "/ordens-coleta")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cliente":"CLI0099","enderecoColeta":"Rua Teste, 123",
                                 "transportadora":"Transportadora IT","frotaPropria":false}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long ordemId = objectMapper.readTree(respostaOrdem).get("id").asLong();

        TestTransaction.flagForCommit();
        TestTransaction.end();
        try {
            mockMvc.perform(post("/api/trocas/" + trocaId + "/ordens-coleta/" + ordemId + "/cancelamento")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.cancelada").value(true));

            TestTransaction.start();
            assertThat(ordemColetaRepository.findById(ordemId).orElseThrow().isCancelada()).isTrue();
            Troca relida = trocaRepository.findById(trocaId).orElseThrow();
            assertThat(relida.getStatus()).isEqualTo(StatusFicha.LIBERADA);
        } finally {
            if (!TestTransaction.isActive()) {
                TestTransaction.start();
            }
            ordemColetaRepository.deleteById(ordemId);
            trocaRepository.deleteById(trocaId);
            empresaRepository.deleteById(new EmpresaId(12, "14"));
            usuarioRepository.deleteById("TROCA03");
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }
}
