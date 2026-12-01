package de.jeisfeld.augendiagnoselib.activities;

import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import de.jeisfeld.augendiagnoselib.R;
import de.jeisfeld.augendiagnoselib.components.ContextMenuReferenceHolder;
import de.jeisfeld.augendiagnoselib.fragments.DisplayImageFragment;
import de.jeisfeld.augendiagnoselib.fragments.EditCommentFragment;
import de.jeisfeld.augendiagnoselib.util.AutoKeyboardLayoutUtility;
import de.jeisfeld.augendiagnoselib.util.AutoKeyboardLayoutUtility.ActivityWithExplicitLayoutTrigger;

/**
 * Base class for displaying images.
 *
 * @author Joerg
 */
public abstract class DisplayImageActivity extends BaseFragmentActivity implements ContextMenuReferenceHolder,
		ActivityWithExplicitLayoutTrigger {
	/**
	 * The fragment tag for the edit fragment.
	 */
	protected static final String FRAGMENT_EDIT_TAG = "FRAGMENT_EDIT_TAG";

	/**
	 * Flag checking if the image is initialized.
	 */
	private boolean mIsInitialized = false;

	// PUBLIC_FIELDS:START
	// Fields required by subclasses.

	/**
	 * The fragment for editing the image comment.
	 */
	@Nullable
	protected EditCommentFragment mFragmentEdit;
	/**
	 * The fragment for displaying the image.
	 */
	protected DisplayImageFragment mFragmentEditedImage;

	/**
	 * The view for the edit fragment.
	 */
	protected View mViewFragmentEdit;
	/**
	 * The view for the main layout.
	 */
	protected ViewGroup mViewLayoutMain;

	/**
	 * The separator line after the edit field.
	 */
	protected View mViewSeparatorAfterEdit;

	/**
	 * The separator line before the edit field.
	 */
	@Nullable
	protected View mViewSeparatorBeforeEdit = null;

	// PUBLIC_FIELDS:END

	/**
	 * A field for storing the fragment which was triggering the context menu. (For implementation of
	 * ContextMenuReferenceHolder).
	 */
	private Object mContextMenuReference;

	/**
	 * Initialize the fragment(s) with the images.
	 */
	protected abstract void initializeImages();

	/**
	 * Hide the system bars and let the viewer use the full window.
	 */
	protected final void configureImmersiveMode() {
		Window window = getWindow();
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			window.setDecorFitsSystemWindows(false);
			WindowInsetsController controller = window.getInsetsController();
			if (controller != null) {
				controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
				controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
			}
		}
		else {
			int flags = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
					| View.SYSTEM_UI_FLAG_LAYOUT_STABLE
					| View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
					| View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
					| View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
					| View.SYSTEM_UI_FLAG_FULLSCREEN;
			window.getDecorView().setSystemUiVisibility(flags);
		}
	}

	/**
	 * Keep the comment editor above the keyboard once the viewer is initialized.
	 */
	protected final void configureKeyboardLayout() {
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
			getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
			View viewer = mViewLayoutMain.getChildAt(0);
			int initialBottomPadding = viewer.getPaddingBottom();
			// The visible display frame can exclude space reserved for the hidden navigation bar.
			viewer.setOnApplyWindowInsetsListener((view, insets) -> {
				int bottomPadding = initialBottomPadding + insets.getInsets(WindowInsets.Type.ime()).bottom;
				if (view.getPaddingBottom() != bottomPadding) {
					view.setPadding(view.getPaddingLeft(), view.getPaddingTop(), view.getPaddingRight(), bottomPadding);
					requestLayout();
				}
				return insets;
			});
			viewer.requestApplyInsets();
		}
		else {
			AutoKeyboardLayoutUtility.assistActivity(this);
		}
	}

	@Override
	protected final void onResume() {
		super.onResume();
	}

	/*
	 * Workaround to ensure that all views have restored status before images are re-initialized.
	 */
	@Override
	public final void onWindowFocusChanged(final boolean hasFocus) {
		if (hasFocus && !mIsInitialized) {
			initializeImages();
			mIsInitialized = true;
		}
	}

	// OVERRIDABLE
	@Override
	protected void onSaveInstanceState(@NonNull final Bundle outState) {
		super.onSaveInstanceState(outState);
		outState.putInt("fragmentEditVisibility", mViewFragmentEdit.getVisibility());
	}

	/**
	 * Start the EditCommentFragment.
	 *
	 * @param fragment the DisplayImageFragment starting the activity
	 * @param text     the old value of the text
	 */
	// OVERRIDABLE
	public void startEditComment(final DisplayImageFragment fragment, final String text) {
		mFragmentEditedImage = fragment;
		showEditFragment(text);
		requestLayout();
	}

	/**
	 * Process the updated comment returned from the EditCommentFragment.
	 *
	 * @param text    The new comment text.
	 * @param success flag indicating if the comment fragment was finished successfully.
	 */
	public final void processUpdatedComment(final String text, final boolean success) {
		if (success) {
			mFragmentEditedImage.storeComment(text);
		}

		hideEditFragment();
		requestLayout();
	}

	/**
	 * Show the edit listFoldersFragment.
	 *
	 * @param text The initial text to be displayed
	 */
	// OVERRIDABLE
	protected void showEditFragment(final String text) {
		// Do not create duplicate edit fragments
		if (mFragmentEdit == null) {
			mFragmentEdit = new EditCommentFragment();
			mFragmentEdit.setParameters(text);

			getSupportFragmentManager().beginTransaction().add(R.id.fragment_edit, mFragmentEdit, FRAGMENT_EDIT_TAG).commit();
			getSupportFragmentManager().executePendingTransactions();
		}

		mViewFragmentEdit.setVisibility(View.VISIBLE);
	}

	/**
	 * Hide the edit listFoldersFragment.
	 */
	// OVERRIDABLE
	protected void hideEditFragment() {
		mFragmentEdit.hideKeyboard();
		getSupportFragmentManager().beginTransaction().remove(mFragmentEdit).commit();
		getSupportFragmentManager().executePendingTransactions();
		mFragmentEdit = null;

		mViewFragmentEdit.setVisibility(View.GONE);
	}

	/**
	 * If in editing mode, just remove the editing frame when pressing back.
	 */
	@Override
	public final void onBackPressed() {
		if (isEditingComment()) {
			hideEditFragment();
			requestLayout();
		}
		else {
			super.onBackPressed();
		}
	}

	// implementation of interface ContactMenuReferenceHolder

	/*
	 * Store a reference to the context menu holder.
	 */
	@Override
	public final void setContextMenuReference(final Object o) {
		mContextMenuReference = o;
	}

	/*
	 * Retrieve a reference to the context menu holder.
	 */
	@Override
	public final Object getContextMenuReference() {
		return mContextMenuReference;
	}

	/**
	 * Get information if the EditCommentFragment is active.
	 *
	 * @return true if the EditCommentFragment is active.
	 */
	private boolean isEditingComment() {
		return mFragmentEdit != null;
	}

}
