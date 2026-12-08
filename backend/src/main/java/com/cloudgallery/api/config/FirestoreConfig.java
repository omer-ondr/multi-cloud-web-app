package com.cloudgallery.api.config;

import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.FirestoreOptions;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FirestoreConfig {

    /**
     * Uses Application Default Credentials: on Cloud Run that is the runtime
     * service account (roles/datastore.user); locally `gcloud auth application-default login`.
     */
    @Bean(destroyMethod = "close")
    Firestore firestore(AppProperties props) {
        FirestoreOptions.Builder builder = FirestoreOptions.getDefaultInstance().toBuilder();
        String projectId = props.gcp() != null ? props.gcp().projectId() : null;
        if (projectId != null && !projectId.isBlank()) {
            builder.setProjectId(projectId);
        }
        return builder.build().getService();
    }
}
