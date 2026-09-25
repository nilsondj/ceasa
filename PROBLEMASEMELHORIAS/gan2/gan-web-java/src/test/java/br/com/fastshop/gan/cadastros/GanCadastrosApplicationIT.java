package br.com.fastshop.gan.cadastros;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.cadastros.repository.PessoaRepository;
import br.com.fastshop.gan.estoque.repository.EstoqueRepository;
import br.com.fastshop.gan.fiscalentrada.repository.NotaFiscalEntradaRepository;
import br.com.fastshop.gan.fiscalsaida.repository.NotaFiscalSaidaRepository;
import br.com.fastshop.gan.listacasamento.repository.ListaCasamentoRepository;
import br.com.fastshop.gan.trocas.repository.TrocaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * Sobe o {@code ApplicationContext} completo (H2 em memória + todas as migrations Flyway) — o
 * gap de "só há testes unitários puros" listado em "Próximos passos" do README.
 *
 * <p>Existe principalmente para pegar exatamente a classe de problema que testes unitários
 * (que instanciam serviços diretamente, sem Spring) nunca detectam: mapeamento JPA quebrado,
 * migração Flyway com erro, ou — o caso real encontrado ao escrever este teste — escopo de
 * component/entity/repository scan (ver Javadoc de {@link GanCadastrosApplication}) estreito
 * demais para um projeto que cresceu de um módulo para onze pacotes irmãos. Autowira um
 * repositório de módulos deliberadamente distantes do pacote {@code cadastros} (Estoque, Trocas,
 * Fiscal Saída, Fiscal Entrada, Lista de Casamento, Assistência Técnica) para provar que o escopo
 * ampliado realmente os alcança, não só documentar a intenção.
 */
@SpringBootTest
class GanCadastrosApplicationIT {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private PessoaRepository pessoaRepository;

    @Autowired
    private EstoqueRepository estoqueRepository;

    @Autowired
    private TrocaRepository trocaRepository;

    @Autowired
    private NotaFiscalSaidaRepository notaFiscalSaidaRepository;

    @Autowired
    private NotaFiscalEntradaRepository notaFiscalEntradaRepository;

    @Autowired
    private ListaCasamentoRepository listaCasamentoRepository;

    @Autowired
    private PedidoDevolucaoCompraRepository pedidoDevolucaoCompraRepository;

    @Test
    void contextoSobeComTodasAsMigrationsETodosOsModulos() {
        assertThat(applicationContext).isNotNull();
        assertThat(pessoaRepository).isNotNull();
        assertThat(estoqueRepository).isNotNull();
        assertThat(trocaRepository).isNotNull();
        assertThat(notaFiscalSaidaRepository).isNotNull();
        assertThat(notaFiscalEntradaRepository).isNotNull();
        assertThat(listaCasamentoRepository).isNotNull();
        assertThat(pedidoDevolucaoCompraRepository).isNotNull();
    }

    @Test
    void repositoriosDeModulosDistantesConseguemConsultarSemErroDeMapeamentoOuSchema() {
        assertThat(pessoaRepository.findAll()).isEmpty();
        assertThat(estoqueRepository.findAll()).isEmpty();
        assertThat(trocaRepository.findAll()).isEmpty();
        assertThat(notaFiscalSaidaRepository.findAll()).isEmpty();
        assertThat(notaFiscalEntradaRepository.findAll()).isEmpty();
        assertThat(listaCasamentoRepository.findAll()).isEmpty();
        assertThat(pedidoDevolucaoCompraRepository.findAll()).isEmpty();
    }
}
