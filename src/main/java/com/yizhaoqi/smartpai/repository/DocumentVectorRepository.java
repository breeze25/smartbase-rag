package com.yizhaoqi.smartpai.repository;

import com.yizhaoqi.smartpai.model.DocumentVector;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface DocumentVectorRepository extends JpaRepository<DocumentVector, Long> {
    List<DocumentVector> findByFileMd5(String fileMd5); // 查询某文件的所有分块

    @Query("""
            select v from DocumentVector v
            where v.fileMd5 = :md5 and v.userId = :owner and v.chunkId >= :start
              and v.vectorId = (select max(other.vectorId) from DocumentVector other
                  where other.fileMd5 = v.fileMd5 and other.userId = v.userId and other.chunkId = v.chunkId)
            order by v.chunkId
            """)
    List<DocumentVector> findReadableChunks(@Param("md5") String md5, @Param("owner") String owner,
                                            @Param("start") int start, Pageable page);
    
    /**
     * 删除指定文件MD5的所有文档向量记录
     * 
     * @param fileMd5 文件MD5
     */
    @Transactional
    @Modifying
    @Query(value = "DELETE FROM document_vectors WHERE file_md5 = ?1", nativeQuery = true)
    void deleteByFileMd5(String fileMd5);
}
