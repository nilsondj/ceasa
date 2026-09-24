package br.com.fastshop.gan.rh.web;

import br.com.fastshop.gan.rh.domain.SaldoPontosVendedor;
import br.com.fastshop.gan.rh.repository.SaldoPontosVendedorRepository;
import br.com.fastshop.gan.rh.service.PontosVendedorService;
import br.com.fastshop.gan.rh.web.dto.QuantidadeRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Extrato de pontos de campanha do vendedor — equivalente a {@code RHVEND}/lançamento manual/débito no PDV. */
@RestController
@RequestMapping("/api/rh/pontos-vendedor")
public class PontosVendedorController {

    private final SaldoPontosVendedorRepository repository;
    private final PontosVendedorService service;

    public PontosVendedorController(SaldoPontosVendedorRepository repository, PontosVendedorService service) {
        this.repository = repository;
        this.service = service;
    }

    @GetMapping("/{codigoVendedor}")
    public SaldoPontosVendedor buscar(@PathVariable String codigoVendedor) {
        return repository.findById(codigoVendedor)
                .orElseGet(() -> new SaldoPontosVendedor(codigoVendedor));
    }

    @PostMapping("/{codigoVendedor}/lancar-ganho")
    public SaldoPontosVendedor lancarGanho(@PathVariable String codigoVendedor,
                                            @Valid @RequestBody QuantidadeRequest request) {
        SaldoPontosVendedor saldo = buscarOuCriar(codigoVendedor);
        service.lancarGanho(saldo, request.quantidade());
        return repository.save(saldo);
    }

    @PostMapping("/{codigoVendedor}/baixar-manualmente")
    public SaldoPontosVendedor baixarManualmente(@PathVariable String codigoVendedor,
                                                  @Valid @RequestBody QuantidadeRequest request) {
        SaldoPontosVendedor saldo = buscarOuCriar(codigoVendedor);
        service.baixarManualmente(saldo, request.quantidade());
        return repository.save(saldo);
    }

    @PostMapping("/{codigoVendedor}/debitar")
    public SaldoPontosVendedor debitar(@PathVariable String codigoVendedor,
                                        @Valid @RequestBody QuantidadeRequest request) {
        SaldoPontosVendedor saldo = buscarOuCriar(codigoVendedor);
        service.debitarPontos(saldo, request.quantidade());
        return repository.save(saldo);
    }

    private SaldoPontosVendedor buscarOuCriar(String codigoVendedor) {
        return repository.findById(codigoVendedor).orElseGet(() -> new SaldoPontosVendedor(codigoVendedor));
    }
}
