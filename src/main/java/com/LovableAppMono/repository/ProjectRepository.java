package com.LovableAppMono.repository;

import com.LovableAppMono.entity.Project;
import com.LovableAppMono.enums.ProjectRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long>{

    @Query("""
            SELECT p FROM Project p
            WHERE p.id = :projectId
                AND p.deletedAt IS NULL
                AND EXISTS (SELECT 1 FROM ProjectMember pm
                            WHERE pm.id.userId = :userId
                            AND pm.id.projectId = :projectId)
            """)
    Optional<Project> findAccessibleProjectById(@Param("projectId") Long projectId, @Param("userId") Long userId);

    @Query("""
            SELECT p AS project, pm.projectRole AS role
            FROM ProjectMember pm
            JOIN pm.project p
            WHERE p.id = :projectId
              AND pm.id.userId = :userId
              AND p.deletedAt IS NULL
            """)
    Optional<ProjectWithRole> findAccessibleProjectByIdWithRole(
            @Param("projectId") Long projectId,
            @Param("userId") Long userId
    );


    @Query("""
            SELECT p as project, pm.projectRole as role
            FROM Project p JOIN ProjectMember pm ON pm.project.id=p.id
            WHERE pm.user.id = :userId
                AND p.deletedAt IS NULL
            ORDER BY p.updatedAt DESC
            """)
    List<ProjectWithRole> findAllAccessibleProjectsByUser(@Param("userId") Long userId);

    public interface ProjectWithRole {
        Project getProject();
        ProjectRole getRole();
    }

}
