package br.com.fiap.fiapx.video.usecase.port.out;

public interface EventSerializerPort {

    String toJson(Object event);
}
