package dagger.hilt.android.lifecycle

/** Marker only, so the shared view models compile unchanged. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class HiltViewModel
