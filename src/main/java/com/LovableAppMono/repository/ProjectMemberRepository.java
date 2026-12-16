package com.LovableAppMono.repository;

import aj.org.objectweb.asm.commons.Remapper;
import com.LovableAppMono.dto.member.MemberResponse;
import com.LovableAppMono.entity.ProjectMember;
import com.LovableAppMono.entity.ProjectMemberId;
import com.LovableAppMono.enums.ProjectRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {

    @Query("""
        SELECT pm.projectRole FROM ProjectMember pm
        WHERE pm.id.projectId = :projectId
          AND pm.id.userId = :userId
        """)
    Optional<ProjectRole> findRoleByProjectIdAndUserId(@Param("projectId") Long projectId, @Param("userId") Long userId);

    List<ProjectMember> findByIdProjectId(Long projectId);

    @Query("""
        SELECT COUNT(pm) FROM ProjectMember pm
        WHERE pm.id.userId = :userId
          AND pm.projectRole = com.LovableAppMono.enums.ProjectRole.OWNER
          AND pm.project.deletedAt IS NULL
        """)
    int countProjectsOwnedByUser(Long userId);
}
