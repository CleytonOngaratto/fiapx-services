package br.com.fiap.fiapx.video.adapter.gateway;

import br.com.fiap.fiapx.video.domain.entity.Video;
import br.com.fiap.fiapx.video.infrastructure.mapper.VideoEntityMapper;
import br.com.fiap.fiapx.video.infrastructure.persistence.VideoJpaEntity;
import br.com.fiap.fiapx.video.usecase.port.out.VideoRepositoryPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class VideoRepositoryGateway implements VideoRepositoryPort {

    private final EntityManager entityManager;

    public VideoRepositoryGateway(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Video save(Video video) {
        VideoJpaEntity entity = entityManager.find(VideoJpaEntity.class, video.id());
        if (entity == null) {
            entity = VideoEntityMapper.toEntity(video);
            entityManager.persist(entity);
        } else {
            VideoEntityMapper.apply(video, entity);
        }
        entityManager.flush();
        return VideoEntityMapper.toDomain(entity);
    }

    @Override
    public Optional<Video> findById(UUID videoId) {
        return Optional.ofNullable(entityManager.find(VideoJpaEntity.class, videoId))
                .map(VideoEntityMapper::toDomain);
    }

    // O consumidor de resultado corre contra o relay pela mesma linha. Sem o lock ele poderia
    // ler RECEIVED de um snapshot anterior ao commit do relay, concluir que a transicao para
    // COMPLETED e invalida, gravar o messageId no inbox e deixar o video parado para sempre
    // com o zip pronto no bucket.
    @Override
    public Optional<Video> findForUpdate(UUID videoId) {
        return Optional.ofNullable(
                        entityManager.find(VideoJpaEntity.class, videoId, LockModeType.PESSIMISTIC_WRITE))
                .map(VideoEntityMapper::toDomain);
    }

    @Override
    public List<Video> findByOwner(String ownerId) {
        return entityManager.createQuery(
                        "select v from VideoJpaEntity v where v.ownerId = :owner order by v.createdAt desc",
                        VideoJpaEntity.class)
                .setParameter("owner", ownerId)
                .getResultList()
                .stream()
                .map(VideoEntityMapper::toDomain)
                .toList();
    }
}
