package br.com.fastshop.gan.diversos.celular.web;

import br.com.fastshop.gan.diversos.celular.domain.OperadoraCelular;
import br.com.fastshop.gan.diversos.celular.service.OperadoraCelularService;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/diversos/operadoras-celular")
public class OperadoraCelularController {

    private final OperadoraCelularService service;

    public OperadoraCelularController(OperadoraCelularService service) {
        this.service = service;
    }

    @GetMapping("/{codigo}/markdown-pos-pago")
    public BigDecimal markdownPosPago(@PathVariable String codigo) {
        OperadoraCelular operadora = service.validarOperadora(codigo);
        return service.calcularMarkdownPosPago(operadora);
    }
}
