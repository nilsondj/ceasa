package br.com.fastshop.gan.cadastros.web.dto;

public record LoginResponse(String token, String tipo) {
    public static LoginResponse de(String token) {
        return new LoginResponse(token, "Bearer");
    }
}
